package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Container;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** In-place, resumable migration; never resets a world or blindly removes another builder's blocks. */
@EventBusSubscriber(modid="realwalkers")
public final class CapitalRebuild {
    private CapitalRebuild(){}
    static boolean running(MinecraftServer s){return RUNNING.containsKey(s);}
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final TicketType<Long> TICKET=TicketType.create("godone_capital_rebuild", Long::compareTo);
    private static final Map<MinecraftServer,Job> RUNNING=new IdentityHashMap<>();
    private static volatile Result lastSaved;
    public record Result(MinecraftServer server, CapitalOrganicStreets.RoyalSite palace,int parcels,int changed){}
    public static Result result(MinecraftServer s){var r=lastSaved;return r!=null&&r.server()==s?r:null;}
    private record Edit(BlockPos pos,BlockState previous,BlockState expected,boolean sourceStreet,boolean destinationStreet,Use originalUse){}
    private record Change(BlockPos pos,BlockState old,BlockState next){}
    static int command(net.minecraft.commands.CommandSourceStack source,boolean build){try{return start(source.getLevel(),build);}catch(Exception e){source.sendFailure(net.minecraft.network.chat.Component.literal(e.getMessage()));return 0;}}
    public static int start(ServerLevel level,boolean apply) throws Exception {
        if(!level.getServer().isSameThread()||RUNNING.containsKey(level.getServer()))return 0;
        var g=CapitalInteriorSurvey.geometry(level).orElseThrow();
        var data=CapitalConstruction.surveyData(level);
        var source=data.recover(g,level.getSeed());
        if(!data.complete||source.isEmpty())throw new IllegalStateException("No saved original capital build survey");
        var old=CapitalInteriorSurvey.assemble(level,g,source);
        if(old.plan().status()!=Status.READY)throw new IllegalStateException("Cannot reconstruct the original generated city");
        var trade=new TreeSet<Cell>();old.plan().gatePaths().values().forEach(trade::addAll);
        var royal=CapitalOrganicStreets.selectPalace(source,g.plaza(),trade);
        var v2=VillageCapitalInteriorPlan.plan(level.getSeed(),source.values(),g.plaza(),old.gates(),g.interior()::contains,royal);
        if(v2.status()!=Status.READY)throw new IllegalStateException("Organic plan failed civic or density checks: "+v2.status());
        var before=CapitalConstruction.compile(level,g,old.plan(),source);
        var after=CapitalConstruction.compile(level,g,v2,source,royal);
        var b=new HashMap<BlockPos,BlockState>();var a=new HashMap<BlockPos,BlockState>();
        var oldStreets=new HashSet<BlockPos>();var newStreets=new HashSet<BlockPos>();
        for(var u:before){b.putAll(u.edits());oldStreets.addAll(u.preserveExisting());}
        for(var u:after){a.putAll(u.edits());newStreets.addAll(u.preserveExisting());}
        var groups=new TreeMap<Cell,List<Edit>>();
        var union=new HashSet<BlockPos>(b.keySet());union.addAll(a.keySet());
        for(var p:union){
            var c=new Cell(p.getX()>>4,p.getZ()>>4);if(!g.interior().contains(c)||!g.ward().contains(p.getX()+.5,p.getY()+.5,p.getZ()+.5))throw new IllegalStateException("Outside city: "+p);
            var oldState=b.get(p);var nextState=a.get(p);
            if(Objects.equals(oldState,nextState))continue;
            var original=source.get(c).use();
            // Original civil paving cannot be inferred from the generated layer in a mixed road parcel.
            if(nextState==null&&oldStreets.contains(p)&&original!=Use.VACANT)continue;
            if(nextState==null)nextState=p.getY()==g.ward().core()-1?Blocks.GRASS_BLOCK.defaultBlockState():Blocks.AIR.defaultBlockState();
            groups.computeIfAbsent(c,k->new ArrayList<>()).add(new Edit(p,oldState,nextState,oldStreets.contains(p),newStreets.contains(p),original));
        }
        groups.values().forEach(v->v.sort(Comparator.<Edit>comparingInt(q->q.expected.isAir()?0:1)
          .thenComparingInt(q->q.expected.isAir()?-q.pos.getY():q.pos.getY()).thenComparing(Edit::pos)));
        var ordered=new ArrayList<>(groups.entrySet());
        ordered.sort(Comparator.comparingInt((Map.Entry<Cell,List<Edit>> e)->CapitalOrganicStreets.distance(e.getKey(),royal.origin()))
             .thenComparing(Map.Entry::getKey));
        RUNNING.put(level.getServer(),new Job(level,g,ordered,apply,royal));
        LOG.info("GODONE_CITY_ORGANIC_PLAN palace={} fit=3x3 roads={} lots={} oldRoads={} chunks={} diffs={}",
             royal,v2.roads().size(),v2.lots().size(),old.plan().roads().size(),groups.size(),union.size());
        return groups.size();
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        var s=event.getServer();var j=RUNNING.get(s);if(j==null)return;
        try{if(j.tick()){j.drop();RUNNING.remove(s);}}
        catch(Exception e){j.drop();RUNNING.remove(s);LOG.error("GODONE_CITY_ORGANIC_STOP placement={} checked={} changed={}",!j.validateOnly,j.i,j.writes,e);}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){var j=RUNNING.remove(e.getServer());if(j!=null)j.drop();}
    private static final class Job {
        final ServerLevel level;
        final CapitalInteriorSurvey.Geometry geometry;
        final List<Map.Entry<Cell,List<Edit>>> chunks;
        final boolean apply; final CapitalOrganicStreets.RoyalSite royal;
        boolean validateOnly=true;
        int i,writes,protectedEdits,delay;
        ChunkPos hold;
        Job(ServerLevel l,CapitalInteriorSurvey.Geometry g,List<Map.Entry<Cell,List<Edit>>> chunks,boolean b,CapitalOrganicStreets.RoyalSite p){level=l;geometry=g;this.chunks=chunks;apply=b;royal=p;}
        void drop(){if(hold!=null){level.getChunkSource().removeRegionTicket(TICKET,hold,0,hold.toLong());hold=null;}}
        boolean tick(){
            if(i==chunks.size()){
                if(validateOnly){
                    LOG.info("GODONE_CITY_ORGANIC_PREFLIGHT chunks={} protectedEdits={}",chunks.size(),protectedEdits);
                    if(!apply)return true;
                    if(protectedEdits>0)throw new IllegalStateException("Original block or inventory differs from approved construction; never overwrite");
                    i=0;validateOnly=false;return false;
                }
                level.getServer().saveEverything(true,false,true);
                lastSaved=new Result(level.getServer(),royal,chunks.size(),writes);
                CapitalBuildPipeline.completed(level,CapitalBuildPipeline.Stage.ORGANIC_STREETS);
                LOG.info("GODONE_CITY_ORGANIC_SAVED chunks={} changed={}",chunks.size(),writes);
                return true;
            }
            var group=chunks.get(i);var c=group.getKey();
            if(hold==null){hold=new ChunkPos(c.x(),c.z());level.getChunkSource().addRegionTicket(TICKET,hold,0,hold.toLong());}
            if(level.getChunkSource().getChunkNow(c.x(),c.z())==null){if(++delay>600)throw new IllegalStateException("Chunk load timeout");return false;}
            delay=0;
            int floor=geometry.ward().core()-1;
            var actions=new ArrayList<Change>();
            int conflicts=0;
            for(var e:group.getValue()){
                var now=level.getBlockState(e.pos);
                if(now.equals(e.expected))continue;
                var tile=level.getBlockEntity(e.pos);
                boolean originalFloor=e.pos.getY()==floor;
                boolean sameOld=e.previous!=null&&(now.equals(e.previous)||
                    now.is(e.previous.getBlock())&&(now.getBlock() instanceof net.minecraft.world.level.block.CropBlock
                      ||now.is(Blocks.FARMLAND)||now.is(Blocks.WATER)||now.getBlock() instanceof net.minecraft.world.level.block.DoorBlock
                      ||now.getBlock() instanceof net.minecraft.world.level.block.BedBlock));
                boolean vacant=originalFloor?
                    CapitalInteriorSurvey.isKnownGround(now)||now.is(Blocks.GRASS_BLOCK):
                    now.isAir()||now.is(Blocks.SHORT_GRASS)||now.is(Blocks.FERN);
                boolean replace=sameOld||(vacant&&(e.previous==null||now.isAir()||originalFloor||
                     (e.sourceStreet&&CapitalInteriorSurvey.isOriginalPaving(now))));
                // Recover only temporary shallow trough spills from the earlier palace preview.
                // The original nine parcels were dry; unrelated water or deeper fluids remain protected.
                if(now.is(Blocks.WATER)&&royal.grounds().contains(c)&&e.pos.getY()==floor+1&&
                    (now.getValue(net.minecraft.world.level.block.LiquidBlock.LEVEL)>0||
                        e.expected.is(Blocks.LIGHT_BLUE_STAINED_GLASS)))replace=true;
                if(e.destinationStreet&&originalFloor&&CapitalInteriorSurvey.isOriginalPaving(now)&&!e.expected.is(Blocks.BRICKS))continue;
                // Preserve player contents and protected changes, including editable blocks not owned by the old plan.
                if(!replace||(tile instanceof Container con&&!con.isEmpty())||(tile!=null&&!sameOld)){
                    if(conflicts++<3)LOG.warn("GODONE_CITY_ORGANIC_CONFLICT pos={} existing={} old={} expected={}",e.pos,now,e.previous,e.expected);
                    continue;
                }
                actions.add(new Change(e.pos,now,e.expected));
            }
            protectedEdits+=conflicts;
            if(!validateOnly){
                if(conflicts>0)throw new IllegalStateException("City parcel changed since preflight");
                apply(level,actions);writes+=actions.size();
                if(i%20==0)LOG.info("GODONE_CITY_ORGANIC_PROGRESS parcel={} /{} changed={}",i+1,chunks.size(),writes);
            }
            i++;drop();return false;
        }
    }
    private static void apply(ServerLevel level,List<Change> actions){
        int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;int done=0;
        try{
            for(var c:actions){if(!level.setBlock(c.pos,c.next,flags))throw new IllegalStateException("Cannot write "+c.pos);done++;}
        }catch(RuntimeException e){
            for(int i=done-1;i>=0;i--){var c=actions.get(i);level.setBlock(c.pos,c.old,flags);}
            throw e;
        }
    }
}
