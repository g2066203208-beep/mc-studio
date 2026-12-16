package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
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

@EventBusSubscriber(modid="realwalkers")
public final class CapitalMasonryQuarter {
 private CapitalMasonryQuarter(){}
 private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
 private static final TicketType<Long> TICKET=TicketType.create("godone_masonry_quarter",Long::compareTo);
 private static final Map<MinecraftServer,Job> JOBS=new IdentityHashMap<>();
 private static volatile Result result;
 public record Result(MinecraftServer server,List<CapitalGrandDistrictPlan.Monument> sites,int houses,int courts,int changed){}
 public static Result result(MinecraftServer s){var r=result;return r!=null&&r.server()==s?r:null;}
 static boolean running(MinecraftServer s){return JOBS.containsKey(s);}
 private record Mark(BlockPos at,BlockState was,BlockState after,boolean openSurface){}
 private record Edit(BlockPos at,BlockState old,BlockState after){}
 public static int begin(ServerLevel l)throws Exception{
    if(!l.getServer().isSameThread()||JOBS.containsKey(l.getServer()))return 0;
    var g=CapitalInteriorSurvey.geometry(l).orElseThrow();var data=CapitalConstruction.surveyData(l);var land=data.recover(g,l.getSeed());
    if(!data.complete||land.isEmpty())throw new IllegalStateException("No verified original capital");
    var legacy=CapitalInteriorSurvey.assemble(l,g,land);var trade=new TreeSet<Cell>();legacy.plan().gatePaths().values().forEach(trade::addAll);
    var palace=CapitalOrganicStreets.selectPalace(land,g.plaza(),trade);
    var city=VillageCapitalInteriorPlan.plan(l.getSeed(),land.values(),g.plaza(),legacy.gates(),g.interior()::contains,palace);
    var built=CapitalDistrictLayout.sites(city,land,palace,l.getSeed());
    var occupied=new HashSet<Cell>();var loc=new HashMap<Cell,CapitalDistrictLayout.Site>();var protectedGround=new HashSet<Cell>();
    Cell farm=null;for(var s:built){
       occupied.addAll(s.parcels());loc.put(s.anchor(),s);if(s.place()==Place.FARM){protectedGround.addAll(s.parcels());farm=s.anchor();}
       if(s.place()==Place.BATH||s.place()==Place.PUBLIC_COURT)protectedGround.addAll(s.parcels());
    }
    protectedGround.addAll(palace.grounds());
    var parks=CapitalGardenCourts.plan(land,city,occupied,g.plaza(),farm,l.getSeed());
    var reserved=new HashSet<Cell>();for(var r:parks){reserved.add(r.land());protectedGround.add(r.land());}
    var closed=new HashSet<>(occupied);closed.addAll(reserved);
    int y=g.ward().core()-1;
    var outlets=CapitalExitPlan.make(city,closed,p->g.baseline().blocks().containsKey(new BlockPos(p.x(),y+6,p.z())),
        p->g.ward().contains(p.x()+.5,y+1,p.z()+.5),g.plaza(),y);
    var gateStreets=new TreeSet<Cell>();
    for(var e:outlets){
       for(int k=0;k<=CapitalExitPlan.distance(e.street(),e.outside());k++)for(int j=-4;j<=4;j++){
           var p=CapitalExitPlan.offset(CapitalExitPlan.offset(e.street(),e.outward(),k),CapitalExitPlan.left(e.outward()),j);
           reserved.add(p.chunk());if(g.interior().contains(p.chunk()))gateStreets.add(p.chunk());
       }
    }
    var dense=CapitalDenseDistrictPlan.plan(l.getSeed(),land,city,built,reserved,g.plaza());
    var roads=new TreeSet<Cell>(city.roads().keySet());roads.addAll(dense.alleys());roads.addAll(gateStreets);
    var denseLots=new HashSet<Cell>();for(var d:dense.buildings())denseLots.add(d.land());occupied.addAll(denseLots);occupied.addAll(reserved);
    var donors=new TreeSet<Cell>();for(var s:built)if(s.place()==Place.HOUSING&&s.parcels().size()==1&&
          !denseLots.contains(s.anchor())&&!reserved.contains(s.anchor()))donors.add(s.anchor());
    var layout=CapitalGrandDistrictPlan.plan(l.getSeed(),land,occupied,roads,g.plaza(),donors);
    var wanted=new HashMap<BlockPos,BlockState>();var owned=new HashMap<BlockPos,BlockState>();var cache=new HashMap<String,BlockState>();
    for(var c:layout.retired())owned.putAll(states(l,cache,loc.get(c).blueprint(),c,y));
    for(var m:layout.landmarks()){
       var facing=VillageCapitalBlueprints.Facing.valueOf(m.face().name());
       var b=m.type()==CapitalGrandDistrictPlan.Landmark.GREAT_HALL?CapitalGreatHallBlueprint.build(facing):CapitalGuildMarketBlueprint.build(facing);
       wanted.putAll(states(l,cache,b,m.anchor(),y));
    }
    for(var home:layout.homes()){
       var f=VillageCapitalBlueprints.Facing.valueOf(home.face().name());
       var b=CapitalDenseInfillBlueprints.build(home.shop()?CapitalDenseInfillBlueprints.Variant.SHOP_ROW:
         Math.floorMod(CapitalOrganicStreets.noise(l.getSeed(),home.cell()),3)==0?CapitalDenseInfillBlueprints.Variant.SERVICE_PASSAGE:
         CapitalDenseInfillBlueprints.Variant.ROW_TWO,f,CapitalOrganicStreets.noise(l.getSeed()^0x31f54cL,home.cell()));
       wanted.putAll(states(l,cache,b,home.cell(),y));
    }
    for(var p:owned.keySet())wanted.putIfAbsent(p,p.getY()==y?Blocks.STONE_BRICKS.defaultBlockState():Blocks.AIR.defaultBlockState());
    var jobs=new TreeMap<Cell,LinkedHashMap<BlockPos,Mark>>();
    var urbanFloor=new HashSet<Cell>(g.interior());urbanFloor.removeAll(protectedGround);
    for(var row:land.values())if(row.use()==Use.PROTECTED)urbanFloor.remove(row.cell());
    for(var cell:urbanFloor)for(int x=0;x<16;x++)for(int z=0;z<16;z++){
       var p=new BlockPos(cell.x()*16+x,y,cell.z()*16+z);
       var material=layout.promenades().contains(cell)?Blocks.BRICKS:layout.courts().contains(cell)?Blocks.COBBLESTONE:Blocks.STONE_BRICKS;
       jobs.computeIfAbsent(cell,k->new LinkedHashMap<>()).put(p,new Mark(p,null,material.defaultBlockState(),true));
    }
    for(var e:wanted.entrySet()){
       var p=e.getKey();var cell=new Cell(p.getX()>>4,p.getZ()>>4);
       if(!g.interior().contains(cell)||!g.ward().contains(p.getX()+.5,p.getY()+.5,p.getZ()+.5))throw new IllegalStateException("New district exceeds city bounds "+p);
       jobs.computeIfAbsent(cell,k->new LinkedHashMap<>()).put(p,new Mark(p,owned.get(p),e.getValue(),false));
    }
    var order=new ArrayList<>(jobs.entrySet());order.sort(Comparator.comparingInt((Map.Entry<Cell,LinkedHashMap<BlockPos,Mark>> e)->CapitalOrganicStreets.distance(e.getKey(),g.plaza())).thenComparing(Map.Entry::getKey));
    JOBS.put(l.getServer(),new Job(l,g,order,layout));
    LOG.info("GODONE_GRAND_PLAN landmarks={} new pairedPlots={} courts={} retired={} total={}",layout.landmarks(),layout.homes().size(),layout.courts().size(),layout.retired(),order.size());
    return order.size();
 }
 private static Map<BlockPos,BlockState> states(ServerLevel l,Map<String,BlockState> cache, VillageCapitalBlueprints.Blueprint b,Cell c,int y)throws Exception{
    var out=new LinkedHashMap<BlockPos,BlockState>();for(var q:b.cells()){
       var s=cache.get(q.blockState());if(s==null){s=BlockStateParser.parseForBlock(l.registryAccess().lookupOrThrow(Registries.BLOCK),q.blockState(),false).blockState();cache.put(q.blockState(),s);}
       var p=q.pos();out.put(new BlockPos(c.x()*16+p.x(),y+p.y(),c.z()*16+p.z()),s);
    }
    return out;
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
    var j=JOBS.get(e.getServer());if(j==null)return;
    try{if(j.tick()){j.drop();JOBS.remove(e.getServer());}}
    catch(Exception ex){j.drop();JOBS.remove(e.getServer());LOG.error("GODONE_GRAND_STOP parcel="+j.i,ex);}
 }
 @SubscribeEvent public static void stop(ServerStoppingEvent e){var j=JOBS.remove(e.getServer());if(j!=null)j.drop();}
 private static final class Job{
    final ServerLevel l;final CapitalInteriorSurvey.Geometry g;final List<Map.Entry<Cell,LinkedHashMap<BlockPos,Mark>>> chunks;
    final CapitalGrandDistrictPlan.Plan layout;int i,wait,changed;boolean check=true;ChunkPos ticket;
    Job(ServerLevel l,CapitalInteriorSurvey.Geometry g,List<Map.Entry<Cell,LinkedHashMap<BlockPos,Mark>>> c,CapitalGrandDistrictPlan.Plan p){this.l=l;this.g=g;chunks=c;layout=p;}
    void drop(){if(ticket!=null){l.getChunkSource().removeRegionTicket(TICKET,ticket,0,ticket.toLong());ticket=null;}}
    boolean tick(){
       if(i==chunks.size()){
          if(check){LOG.info("GODONE_GRAND_PREFLIGHT chunks={}",chunks.size());check=false;i=0;return false;}
          l.getServer().saveEverything(true,false,true);
          CapitalBuildPipeline.completed(l,CapitalBuildPipeline.Stage.GRAND_DISTRICTS);
          result=new Result(l.getServer(),layout.landmarks(),layout.homes().size(),layout.courts().size(),changed);
          LOG.info("GODONE_GRAND_SAVED landmarks={} houses={} pavedCourts={} edited={}",layout.landmarks().size(),layout.homes().size(),layout.courts().size(),changed);
          return true;
       }
       var group=chunks.get(i);var cell=group.getKey();
       if(ticket==null){ticket=new ChunkPos(cell.x(),cell.z());l.getChunkSource().addRegionTicket(TICKET,ticket,0,ticket.toLong());}
       if(l.getChunkSource().getChunkNow(cell.x(),cell.z())==null){if(++wait>600)throw new IllegalStateException("Survey parcel not loaded");return false;}
       wait=0;var toWrite=new ArrayList<Edit>();int y=g.ward().core()-1;
       for(var m:group.getValue().values()){
          var p=m.at;var old=l.getBlockState(p);
          if(m.after.equals(old))continue;
          if(m.openSurface){
            // Preserve all existing red brick/stone lanes, planted flower beds, working farms and player fixtures.
            if(!old.is(Blocks.GRASS_BLOCK)&&!old.is(Blocks.DIRT)&&!old.is(Blocks.COARSE_DIRT)&&!old.is(Blocks.ROOTED_DIRT))continue;
            if(!l.isEmptyBlock(p.above())||!l.isEmptyBlock(p.above(2)))continue;
          }else{
            var tile=l.getBlockEntity(p);boolean owned=m.was!=null&&(m.was.equals(old)||old.is(m.was.getBlock())&&
                (old.getBlock() instanceof net.minecraft.world.level.block.DoorBlock||old.getBlock() instanceof net.minecraft.world.level.block.BedBlock));
            var allowed=p.getY()==y?(CapitalInteriorSurvey.isKnownGround(old)||old.is(Blocks.BRICKS)):
                old.isAir()||old.is(Blocks.SHORT_GRASS)||old.is(Blocks.FERN);
            if(!owned&&!allowed||tile!=null&&!owned||tile instanceof Container k&&!k.isEmpty())
                throw new IllegalStateException("Protected existing block at "+p+" actual="+old+" old="+m.was+" new="+m.after);
          }
          toWrite.add(new Edit(p,old,m.after));
       }
       if(!check){
          toWrite.sort(Comparator.<Edit>comparingInt(e->e.after.isAir()?0:1)
             .thenComparingInt(e->e.after.isAir()?-e.at.getY():e.at.getY()).thenComparing(Edit::at));
          int n=0,flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
          try{for(var x:toWrite){if(!l.setBlock(x.at,x.after,flags))throw new IllegalStateException("Cannot place "+x.at);n++;}}
          catch(RuntimeException e){for(int k=n-1;k>=0;k--){var x=toWrite.get(k);l.setBlock(x.at,x.old,flags);}throw e;}
          changed+=toWrite.size();
          if((i+1)%40==0)LOG.info("GODONE_GRAND_PROGRESS {} / {}",i+1,chunks.size());
       }
       i++;drop();return false;
    }
 }
}
