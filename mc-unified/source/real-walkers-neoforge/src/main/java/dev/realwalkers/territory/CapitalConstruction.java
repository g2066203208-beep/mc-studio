package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** Native phased capital construction with bounded chunk tickets and fail-closed ground/structure checks. */
@EventBusSubscriber(modid="realwalkers")
public final class CapitalConstruction {
    private CapitalConstruction(){}
    static boolean running(MinecraftServer s){return JOBS.containsKey(s);}
    private static final TicketType<Long> TICKET=TicketType.create("godone_capital_interior",Long::compareTo);
    private static final Map<MinecraftServer,Job> JOBS=new IdentityHashMap<>();
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    static record Unit(String label,Set<Cell> plots,Map<BlockPos,BlockState> edits,Set<BlockPos> preserveExisting){}
    private record Change(BlockPos pos,BlockState old,BlockState state){}
    @SubscribeEvent public static void commands(RegisterCommandsEvent event){
        event.getDispatcher().register(Commands.literal("godone_capital_construct").requires(s->s.hasPermission(2))
            .then(Commands.literal("rebuild").executes(c->CapitalRebuild.command(c.getSource(),true)))
            .then(Commands.literal("rebuild_preview").executes(c->CapitalRebuild.command(c.getSource(),false)))
            .then(Commands.literal("inspect").executes(c->start(c.getSource().getLevel(),false)))
            .then(Commands.literal("build").executes(c->start(c.getSource().getLevel(),true)))
            .then(Commands.literal("status").executes(c->{
                var j=JOBS.get(c.getSource().getServer());
                c.getSource().sendSuccess(()->Component.literal(j==null?"没有施工任务":j.status()),false);
                return j==null?0:1;
            })));
    }
    public static int start(ServerLevel l,boolean build){
        if(l!=l.getServer().overworld()||JOBS.containsKey(l.getServer()))return 0;
        var g=CapitalInteriorSurvey.geometry(l).orElseThrow(()->new IllegalStateException("原城门、城墙或广场锚点未核齐"));
        var job=new Job(l,g,build);JOBS.put(l.getServer(),job);
        var snapshot=surveyData(l);
        if(snapshot.complete&&build){JOBS.remove(l.getServer());return 0;}
        var prior=snapshot.recover(g,l.getSeed());
        if(!prior.isEmpty()){job.rows.putAll(prior);job.pending.clear();}
        LOG.info("GODONE_CITY_INTERIOR_SURVEY_BEGIN chunks={}",g.interior().size());
        return g.interior().size();
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();var j=JOBS.get(s);if(j==null)return;
        try{if(j.tick()){JOBS.remove(s);j.release();}}
        catch(Exception ex){JOBS.remove(s);j.release();LOG.error("GODONE_CITY_INTERIOR_STOP {}",j.status(),ex);}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){var j=JOBS.remove(e.getServer());if(j!=null)j.release();}
    static SurveyData surveyData(ServerLevel l){
        return l.getDataStorage().computeIfAbsent(SurveyData.FACTORY,"godone_capital_construction_survey");
    }
    /** Reuses the original ground survey if an interruption occurred after the first placement. */
    static final class SurveyData extends net.minecraft.world.level.saveddata.SavedData {
        static final Factory<SurveyData> FACTORY=new Factory<>(SurveyData::new,SurveyData::load,null);
        long seed; int[] packed=new int[0];boolean complete;
        static SurveyData load(net.minecraft.nbt.CompoundTag tag,net.minecraft.core.HolderLookup.Provider p){
            var d=new SurveyData();d.seed=tag.getLong("Seed");d.packed=tag.getIntArray("Plots");d.complete=tag.getBoolean("Complete");return d;
        }
        public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag tag,net.minecraft.core.HolderLookup.Provider p){
            tag.putLong("Seed",seed);tag.putIntArray("Plots",packed);tag.putBoolean("Complete",complete);return tag;
        }
        Map<Cell,Survey> recover(CapitalInteriorSurvey.Geometry g,long worldSeed){
            if(seed!=worldSeed||packed.length!=g.interior().size()*5)return Map.of();
            var out=new TreeMap<Cell,Survey>();
            for(int i=0;i<packed.length;i+=5){
                var c=new Cell(packed[i],packed[i+1]);int u=packed[i+2],y=packed[i+3];
                if(!g.interior().contains(c)||out.containsKey(c)||u<0||u>=Use.values().length||y!=g.ward().core()-1)return Map.of();
                var sides=EnumSet.noneOf(Side.class);
                for(var side:Side.values())if((packed[i+4]&(1<<side.ordinal()))!=0)sides.add(side);
                out.put(c,new Survey(c,Use.values()[u],y,sides));
            }
            return out;
        }
        void remember(Map<Cell,Survey> rows,long s){
            int[] a=new int[rows.size()*5];int i=0;
            for(var row:rows.values()){
                a[i++]=row.cell().x();a[i++]=row.cell().z();a[i++]=row.use().ordinal();a[i++]=row.floorY();
                int mask=0;for(var side:row.ports())mask|=1<<side.ordinal();a[i++]=mask;
            }
            seed=s;packed=a;setDirty();
        }
    }
    private static final class Job {
        final ServerLevel level;
        final CapitalInteriorSurvey.Geometry geometry;
        final boolean build;
        final ArrayDeque<Cell> pending;
        final TreeMap<Cell,Survey> rows=new TreeMap<>();
        final Set<Cell> tickets=new HashSet<>();
        List<Unit> units;
        int index,applied,blocks,wait;
        boolean preflight=true;
        Job(ServerLevel l,CapitalInteriorSurvey.Geometry g,boolean b){
            level=l;geometry=g;build=b;
            pending=new ArrayDeque<>(g.interior().stream().sorted(Comparator.comparingInt(
              (Cell c)->Math.abs(c.x()-g.plaza().x())+Math.abs(c.z()-g.plaza().z())).thenComparing(Cell::compareTo)).toList());
        }
        String status(){return "勘测 "+rows.size()+"/"+geometry.interior().size()+"，已保存模块 "+applied+"，方块 "+blocks;}
        void hold(Cell c) {
            if(!tickets.add(c))return;
            var p=new ChunkPos(c.x(),c.z());level.getChunkSource().addRegionTicket(TICKET,p,0,p.toLong());
        }
        void drop(Cell c) {
            if(!tickets.remove(c))return;
            var p=new ChunkPos(c.x(),c.z());level.getChunkSource().removeRegionTicket(TICKET,p,0,p.toLong());
        }
        void release(){for(var c:List.copyOf(tickets))drop(c);}
        boolean loaded(Cell c){return level.getChunkSource().getChunkNow(c.x(),c.z())!=null;}
        boolean tick() throws Exception {
            if(units==null){
                if(!pending.isEmpty()||!tickets.isEmpty()){
                    while(tickets.size()<4&&!pending.isEmpty())hold(pending.removeFirst());
                    boolean advanced=false;
                    for(var c:List.copyOf(tickets)){
                        var row=CapitalInteriorSurvey.surveyCell(level,geometry,c);
                        if(row!=null){rows.put(c,row);drop(c);advanced=true;}
                    }
                    waiting(advanced);return false;
                }
                var p=CapitalInteriorSurvey.assemble(level,geometry,rows);
                LOG.info("GODONE_CITY_INTERIOR_LAYOUT status={} roads={} lots={} protection={} gates={}",p.plan().status(),p.plan().roads().size(),p.plan().lots().size(),p.protectedCells(),p.gates());
                LOG.info("GODONE_CITY_INTERIOR_TYPES {}",p.plan().lots().values().stream().collect(java.util.stream.Collectors.groupingBy(Lot::place,java.util.stream.Collectors.counting())));
                units=compile(level,geometry,p.plan(),rows);
                index=0;return false;
            }
            if(index==units.size()){
                if(preflight){
                    LOG.info("GODONE_CITY_INTERIOR_PREFLIGHT modules={}",units.size());
                    if(!build)return true;
                    var snapshot=surveyData(level);
                    snapshot.remember(rows,level.getSeed());
                    level.getDataStorage().save();
                    preflight=false;index=0;return false;
                }
                level.getServer().saveEverything(true,false,true);
                var snapshot=surveyData(level);snapshot.complete=true;snapshot.setDirty();level.getDataStorage().save();
                CapitalBuildPipeline.completed(level,CapitalBuildPipeline.Stage.BASE);
                LOG.info("GODONE_CITY_INTERIOR_SAVED modules={} blocks={}",applied,blocks);
                return true;
            }
            var unit=units.get(index);for(var c:unit.plots)hold(c);
            if(!unit.plots.stream().allMatch(this::loaded)){waiting(false);return false;}
            waiting(true);
            var available=changes(level,geometry,unit);
            if(!preflight){
                write(level,available);
                blocks+=available.size();applied++;
                if(applied%12==0)LOG.info("GODONE_CITY_INTERIOR_PROGRESS {} of {}",applied,units.size());
            }
            release();index++;return false;
        }
        private void waiting(boolean advance){if(advance)wait=0;else if(++wait>600)throw new IllegalStateException("Timed out waiting for original city chunk");}
    }
    static List<Unit> compile(ServerLevel level,CapitalInteriorSurvey.Geometry g,Plan plan,Map<Cell,Survey> survey) throws Exception {
        return compile(level,g,plan,survey,null);
    }
    static List<Unit> compile(ServerLevel level,CapitalInteriorSurvey.Geometry g,Plan plan,Map<Cell,Survey> survey,
          CapitalOrganicStreets.RoyalSite royal) throws Exception {
        var layout=CapitalDistrictLayout.sites(plan,survey,royal,level.getSeed());
        var roads=new TreeMap<Cell,LinkedHashSet<BlockPos>>();
        for(var r:plan.roads().values()){
            var positions=roads.computeIfAbsent(r.cell(),k->new LinkedHashSet<>());
            int h=r.clearWidth()/2;
            for(int a=8-h;a<=8+h;a++)for(int b=8-h;b<=8+h;b++)positions.add(at(r.cell(),a,r.floorY(),b));
            for(var side:r.joins())branch(positions,r.cell(),r.floorY(),side,8,h);
        }
        var structures=new ArrayList<Unit>();
        var stateCache=new HashMap<String,BlockState>();
        for(var site:layout){
            var b=site.blueprint();
            var edits=new LinkedHashMap<BlockPos,BlockState>();
            int floor=survey.get(site.anchor()).floorY();
            if(b==null){
                for(int x=2;x<=13;x++)for(int z=2;z<=13;z++)edits.put(at(site.anchor(),x,floor,z),
                    (x==2||x==13||z==2||z==13)?Blocks.STONE_BRICKS.defaultBlockState():Blocks.COBBLESTONE.defaultBlockState());
            }else{
                for(var part:b.cells()){
                    var local=part.pos();
                    var state=stateCache.get(part.blockState());
                    if(state==null){
                        state=BlockStateParser.parseForBlock(level.registryAccess().lookupOrThrow(Registries.BLOCK),part.blockState(),false).blockState();
                        stateCache.put(part.blockState(),state);
                    }
                    if(royal!=null&&site.place()==Place.MARKET&&local.y()==0&&
                        (state.is(Blocks.STONE_BRICKS)||state.is(Blocks.COBBLESTONE)||state.is(Blocks.POLISHED_ANDESITE)))
                        state=Blocks.BRICKS.defaultBlockState();
                    edits.put(at(site.anchor(),local.x(),floor+local.y(),local.z()),state);
                }
                for(var entrance:b.entrances()){
                    var a=entrance.approach();
                    var streetFacing=site.facing();
                    var c=new Cell(site.anchor().x()+Math.floorDiv(a.x(),16),site.anchor().z()+Math.floorDiv(a.z(),16));
                    var street=c.move(streetFacing);
                    var route=roads.get(street);
                    if(route==null)throw new IllegalStateException("No physical street for "+site.place()+" "+street);
                    int along=(streetFacing==Side.NORTH||streetFacing==Side.SOUTH)?Math.floorMod(a.x(),16):Math.floorMod(a.z(),16);
                    branch(route,street,floor,streetFacing.opposite(),along,1);
                    // Fill the porch mouth; the blueprint supplies the remainder of the path to the door.
                    edits.put(at(site.anchor(),a.x(),floor,a.z()),Blocks.STONE_BRICKS.defaultBlockState());
                }
            }
            structures.add(new Unit(site.place().name(),site.parcels(),edits,Set.of()));
        }
        var units=new ArrayList<Unit>();
        for(var e:roads.entrySet()){
            var edits=new LinkedHashMap<BlockPos,BlockState>();
            boolean red=royal!=null&&(plan.roads().get(e.getKey()).clearWidth()==9||e.getKey().equals(g.plaza())||
                                       CapitalOrganicStreets.distance(e.getKey(),royal.approach())<=1);
            for(var p:e.getValue())edits.put(p,red?Blocks.BRICKS.defaultBlockState():Blocks.STONE_BRICKS.defaultBlockState());
            units.add(new Unit("STREET",Set.of(e.getKey()),edits,e.getValue()));
        }
        units.addAll(structures);
        return List.copyOf(units);
    }
    private static void branch(Set<BlockPos> road,Cell c,int y,Side side,int axis,int h){
        for(int lat=Math.max(0,axis-h);lat<=Math.min(15,axis+h);lat++)
            for(int depth=0;depth<=8;depth++)road.add(switch(side){
                case NORTH->at(c,lat,y,depth);case SOUTH->at(c,lat,y,15-depth);
                case WEST->at(c,depth,y,lat);case EAST->at(c,15-depth,y,lat);
            });
        // Offset doors (e.g. corner shops) have a lateral link to the common carriage strip.
        for(int lat=Math.min(8,axis);lat<=Math.max(8,axis);lat++)for(int mid=7;mid<=8;mid++)
            road.add((side==Side.NORTH||side==Side.SOUTH)?at(c,lat,y,mid):at(c,mid,y,lat));
    }
    private static BlockPos at(Cell c,int x,int y,int z){return new BlockPos(c.x()*16+x,y,c.z()*16+z);}
    private static List<Change> changes(ServerLevel l,CapitalInteriorSurvey.Geometry g,Unit u){
        var result=new ArrayList<Change>();
        int y=g.ward().core()-1;
        for(var e:u.edits.entrySet()){
            var p=e.getKey();var old=l.getBlockState(p);var after=e.getValue();
            var cell=new Cell(p.getX()>>4,p.getZ()>>4);
            if(!u.plots.contains(cell)||!g.interior().contains(cell)||
                !g.ward().contains(p.getX()+.5,p.getY()+.5,p.getZ()+.5))
                throw new IllegalStateException("Construction exceeds its lot: "+p);
            if(old.equals(after))continue;
            if(u.preserveExisting.contains(p)&&CapitalInteriorSurvey.isOriginalPaving(old))continue;
            if(l.getBlockEntity(p)!=null||!old.getFluidState().isEmpty()|| (p.getY()==y
                ? !CapitalInteriorSurvey.isKnownGround(old)||CapitalInteriorSurvey.isOriginalPaving(old)
                : !old.isAir()&&!old.is(Blocks.SHORT_GRASS)&&!old.is(Blocks.FERN)))
                throw new IllegalStateException("Existing block protected at "+p+" in "+u.label+" ("+old+")");
            if(u.preserveExisting.contains(p)&&(!l.isEmptyBlock(p.above())||!l.isEmptyBlock(p.above(2))))
                throw new IllegalStateException("Street is obstructed at "+p);
            result.add(new Change(p,old,after));
        }
        return result;
    }
    private static void write(ServerLevel l,List<Change> list){
        int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE, applied=0;
        try{
            for(var e:list){if(!l.setBlock(e.pos,e.state,flags))throw new IllegalStateException("Failed to place "+e.pos);applied++;}
            for(var e:list)if(!l.getBlockState(e.pos).equals(e.state))throw new IllegalStateException("Placement did not persist in chunk "+e.pos);
        }catch(RuntimeException ex){
            for(int i=applied-1;i>=0;i--){var e=list.get(i);l.setBlock(e.pos,e.old,flags);}
            throw ex;
        }
    }
}
