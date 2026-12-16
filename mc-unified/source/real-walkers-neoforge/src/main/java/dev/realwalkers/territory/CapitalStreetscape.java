package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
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

/** Finishes complete connected streets and selected public green spaces in a saved capital. */
@EventBusSubscriber(modid="realwalkers")
public final class CapitalStreetscape {
    private CapitalStreetscape(){}
    static boolean running(MinecraftServer s){return JOBS.containsKey(s);}
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final TicketType<Long> TICKET=TicketType.create("godone_capital_streetscape",Long::compareTo);
    private static final Map<MinecraftServer,Job> JOBS=new IdentityHashMap<>();
    private static volatile Report report;
    public record Report(MinecraftServer server,int roads,int gardens,int changed,Cell palace){}
    public static Report result(MinecraftServer s){var r=report;return r!=null&&r.server==s?r:null;}
    private record Unit(Cell cell,Map<BlockPos,BlockState> states,boolean road){}
    private record Edit(BlockPos p,BlockState old,BlockState next){}
    @SubscribeEvent public static void register(RegisterCommandsEvent e){
        e.getDispatcher().register(Commands.literal("godone_capital_streetscape").requires(s->s.hasPermission(2))
          .executes(c->{try{return begin(c.getSource().getLevel());}catch(Exception ex){
              c.getSource().sendFailure(net.minecraft.network.chat.Component.literal(ex.getMessage()));return 0;}}));
    }
    public static int begin(ServerLevel l)throws Exception{
        if(!l.getServer().isSameThread()||JOBS.containsKey(l.getServer()))return 0;
        var g=CapitalInteriorSurvey.geometry(l).orElseThrow();
        var saved=CapitalConstruction.surveyData(l);var rows=saved.recover(g,l.getSeed());
        if(!saved.complete||rows.isEmpty())throw new IllegalStateException("A completed capital is required");
        var legacy=CapitalInteriorSurvey.assemble(l,g,rows);
        var trade=new TreeSet<Cell>();legacy.plan().gatePaths().values().forEach(trade::addAll);
        var palace=CapitalOrganicStreets.selectPalace(rows,g.plaza(),trade);
        var plan=VillageCapitalInteriorPlan.plan(l.getSeed(),rows.values(),g.plaza(),legacy.gates(),g.interior()::contains,palace);
        var sites=CapitalDistrictLayout.sites(plan,rows,palace,l.getSeed());
        var occupied=new HashSet<Cell>();var publicDestinations=new TreeSet<Cell>();var doors=new ArrayList<CapitalPavedNetwork.Access>();
        Cell farm=null;
        for(var site:sites){
            occupied.addAll(site.parcels());
            if(site.place()==Place.FARM)farm=site.anchor();
            if(site.blueprint()==null)continue;
            for(var e:site.blueprint().entrances()){
                var q=e.approach();var p=new CapitalPavedNetwork.P(site.anchor().x()*16+q.x(),site.anchor().z()*16+q.z());
                doors.add(new CapitalPavedNetwork.Access(p,site.facing()));
                if(site.place()==Place.MARKET)publicDestinations.add(p.step(site.facing()).chunk());
            }
        }
        // The original stand-alone shophouse predates city generation. This protected parcel remains untouched.
        publicDestinations.add(palace.approach());
        var greens=CapitalGardenCourts.plan(rows,plan,occupied,g.plaza(),farm,l.getSeed());
        for(var green:greens){
            var porch=front(green.land(),green.facing());
            doors.add(new CapitalPavedNetwork.Access(porch,green.facing()));
        }
        var route=CapitalPavedNetwork.make(plan,g.plaza(),doors,publicDestinations);
        var main=new ArrayList<Unit>();
        int y=g.ward().core()-1;
        for(var c:plan.roads().keySet()){
            var blocks=new LinkedHashMap<BlockPos,BlockState>();
            for(int x=0;x<16;x++)for(int z=0;z<16;z++){
                var mark=route.ground().get(new CapitalPavedNetwork.P(16*c.x()+x,16*c.z()+z));
                var state=mark==null?Blocks.GRASS_BLOCK: switch(mark){
                    case BRICK->Blocks.BRICKS;case SETTS->Blocks.STONE_BRICKS;case CURB->Blocks.POLISHED_ANDESITE;
                };
                blocks.put(new BlockPos(16*c.x()+x,y,16*c.z()+z),state.defaultBlockState());
            }
            main.add(new Unit(c,blocks,true));
        }
        for(var p:greens)main.add(new Unit(p.land(),garden(l,p,y,l.getSeed()),false));
        JOBS.put(l.getServer(),new Job(l,g,palace,main,plan.roads().size(),greens.size()));
        LOG.info("GODONE_STREETSCAPE_PLAN roads={} greens={} terracedBays={} trackedSeams={}",plan.roads().size(),greens,route.arterials().size(),route.connections().size());
        return main.size();
    }
    private static CapitalPavedNetwork.P front(Cell p,Side facing){
        return switch(facing){
            case EAST->new CapitalPavedNetwork.P(p.x()*16+15,p.z()*16+8);
            case WEST->new CapitalPavedNetwork.P(p.x()*16,p.z()*16+8);
            case NORTH->new CapitalPavedNetwork.P(p.x()*16+8,p.z()*16);
            case SOUTH->new CapitalPavedNetwork.P(p.x()*16+8,p.z()*16+15);
        };
    }
    private static Map<BlockPos,BlockState> garden(ServerLevel l,CapitalGardenCourts.Park p,int y,long seed)throws Exception{
        var m=new LinkedHashMap<BlockPos,BlockState>();var n=new Random(CapitalOrganicStreets.noise(seed,p.land()));
        int ox=p.land().x()*16,oz=p.land().z()*16;
        int angle=p.facing().ordinal();
        class Plot{
            void put(int x,int h,int z,String block)throws Exception{
                int rx=switch(angle){case 0->x;case 1->15-z;case 2->15-x;default->z;};
                int rz=switch(angle){case 0->z;case 1->x;case 2->15-z;default->15-x;};
                if(block.contains("facing=north")||block.contains("facing=south")){
                    var d=block.contains("facing=north")?Side.NORTH:Side.SOUTH;
                    block=block.replace("facing="+d.name().toLowerCase(Locale.ROOT),
                     "facing="+Side.values()[(d.ordinal()+angle)%4].name().toLowerCase(Locale.ROOT));
                }
                var b=BlockStateParser.parseForBlock(l.registryAccess().lookupOrThrow(Registries.BLOCK),"minecraft:"+block,false).blockState();
                m.put(new BlockPos(ox+rx,y+h,oz+rz),b);
            }
        }
        var a=new Plot();
        for(int z=0;z<=11;z++)for(int x=7;x<=9;x++)a.put(x,0,z,"coarse_dirt");
        boolean farm=p.kind()==CapitalGardenCourts.Kind.PADDOCK;
        if(farm){
            for(int x=1;x<15;x++){
                if(x!=8)a.put(x,1,2,"oak_fence");
                a.put(x,1,14,"oak_fence");
            }
            a.put(8,1,2,"oak_fence_gate[facing=north]");
            for(int z=3;z<14;z++){a.put(1,1,z,"oak_fence");a.put(14,1,z,"oak_fence");}
            for(int i=0;i<3;i++)a.put(11+i,1,12,"hay_block[axis=y]");
            for(int x=2;x<=4;x++)a.put(x,1,12,"barrel[facing=north]");
        }else{
            for(int z=5;z<=11;z++)for(int x=5;x<=11;x++)
                if((x>5&&x<11)||(z>5&&z<11))a.put(x,0,z,p.kind()==CapitalGardenCourts.Kind.POCKET_SQUARE?"bricks":"coarse_dirt");
            for(int x:new int[]{3,12}){
                int z=5+n.nextInt(6),height=3+n.nextInt(2);
                for(int h=1;h<=height;h++)a.put(x,h,z,"oak_log[axis=y]");
                for(int dx=-2;dx<=2;dx++)for(int dz=-2;dz<=2;dz++)for(int layer=0;layer<=1;layer++)
                    if(Math.abs(dx)+Math.abs(dz)<=3-layer&&!(dx==0&&dz==0&&layer==0))a.put(x+dx,height+layer,z+dz,"oak_leaves[persistent=true]");
            }
            for(int x=6;x<=10;x++)a.put(x,1,12,"spruce_stairs[facing=north]");
            for(int i=0;i<7;i++){
                int x=2+i*2,z=13+(i%2);
                a.put(x,1,z,i%3==0?"cornflower":i%3==1?"oxeye_daisy":"poppy");
            }
            a.put(6,1,3,"cobblestone_wall");a.put(6,2,3,"lantern");
        }
        return m;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var j=JOBS.get(e.getServer());if(j==null)return;
        try{if(j.tick()){j.release();JOBS.remove(e.getServer());}}
        catch(Exception ex){j.release();JOBS.remove(e.getServer());LOG.error("GODONE_STREETSCAPE_STOP unit="+j.index,ex);}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){var j=JOBS.remove(e.getServer());if(j!=null)j.release();}
    private static final class Job {
        final ServerLevel level;final CapitalInteriorSurvey.Geometry city;final CapitalOrganicStreets.RoyalSite palace;
        final List<Unit> work;final int roads,greens;int index,changed,wait;boolean check=true;ChunkPos hold;
        Job(ServerLevel l,CapitalInteriorSurvey.Geometry g,CapitalOrganicStreets.RoyalSite p,List<Unit>w,int r,int n){level=l;city=g;palace=p;work=w;roads=r;greens=n;}
        void release(){if(hold!=null){level.getChunkSource().removeRegionTicket(TICKET,hold,0,hold.toLong());hold=null;}}
        boolean tick(){
            if(index>=work.size()){
                if(check){LOG.info("GODONE_STREETSCAPE_PREFLIGHT units={}",work.size());check=false;index=0;return false;}
                level.getServer().saveEverything(true,false,true);
                report=new Report(level.getServer(),roads,greens,changed,palace.origin());
                CapitalBuildPipeline.completed(level,CapitalBuildPipeline.Stage.PUBLIC_REALM);
                LOG.info("GODONE_STREETSCAPE_SAVED roads={} gardens={} changed={}",roads,greens,changed);
                return true;
            }
            var u=work.get(index);var c=u.cell;
            if(hold==null){hold=new ChunkPos(c.x(),c.z());level.getChunkSource().addRegionTicket(TICKET,hold,0,hold.toLong());}
            if(level.getChunkSource().getChunkNow(c.x(),c.z())==null){if(++wait>600)throw new IllegalStateException("Chunk not loaded");return false;}
            wait=0;var edits=new ArrayList<Edit>();
            for(var pair:u.states.entrySet()){
                var p=pair.getKey();var to=pair.getValue();var from=level.getBlockState(p);
                if(!city.interior().contains(c)||!city.ward().contains(p.getX()+.5,p.getY()+.5,p.getZ()+.5))throw new IllegalStateException("Outside city "+p);
                if(from.equals(to))continue;
                if(u.road){
                    // Original timbers on the gate threshold, constructed entries, and objects stay intact.
                    if(from.is(Blocks.OAK_PLANKS)||from.is(Blocks.SPRUCE_PLANKS)||from.is(Blocks.STRIPPED_SPRUCE_LOG))continue;
                    if(!CapitalInteriorSurvey.isKnownGround(from)&&!from.is(Blocks.BRICKS))continue;
                    var above=level.getBlockState(p.above());
                    if(!above.isAir()&&!above.is(Blocks.SHORT_GRASS)&&!above.is(Blocks.FERN))continue;
                }else{
                    boolean floor=p.getY()==city.ward().core()-1;
                    if(floor?(!from.is(Blocks.GRASS_BLOCK)&&!from.is(Blocks.DIRT)&&!from.is(Blocks.COARSE_DIRT)):
                      !from.isAir()&&!from.is(Blocks.SHORT_GRASS)&&!from.is(Blocks.FERN))
                        throw new IllegalStateException("Public garden would touch existing work at "+p+" "+from);
                }
                if(level.getBlockEntity(p)!=null)continue;
                edits.add(new Edit(p,from,to));
            }
            if(!check){
                int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE,n=0;
                try{
                    for(var edit:edits){if(!level.setBlock(edit.p,edit.next,flags))throw new IllegalStateException("Cannot write "+edit.p);n++;}
                }catch(RuntimeException error){
                    for(int k=n-1;k>=0;k--){var edit=edits.get(k);level.setBlock(edit.p,edit.old,flags);}
                    throw error;
                }
                changed+=edits.size();
            }
            release();index++;return false;
        }
    }
}
