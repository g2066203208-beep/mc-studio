package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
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
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;
import static dev.realwalkers.territory.CapitalPavedNetwork.P;

/** Extend the saved town without treating pre-existing buildings, inventories or curtain walls as disposable terrain. */
@EventBusSubscriber(modid="realwalkers")
public final class CapitalDensityExpansion {
 private CapitalDensityExpansion(){}
    static boolean running(MinecraftServer s){return JOBS.containsKey(s);}
 private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
 private static final TicketType<Long> TICKET=TicketType.create("godone_capital_infill",Long::compareTo);
 private static final Map<MinecraftServer,Job> JOBS=new IdentityHashMap<>();
 private static volatile Result result;
 public record Result(MinecraftServer server,int gates,int newPlots,int renewal,Cell palace){}
 public static Result result(MinecraftServer s){var r=result;return r!=null&&r.server()==s?r:null;}
 private record Directive(BlockPos p,BlockState before,BlockState next,boolean paving){}
 private record Change(BlockPos p,BlockState old,BlockState next){}
 @SubscribeEvent public static void commands(RegisterCommandsEvent e){
  e.getDispatcher().register(Commands.literal("godone_capital_densify").requires(s->s.hasPermission(2)).executes(c->{
    try{return begin(c.getSource().getLevel());}catch(Exception ex){
     c.getSource().sendFailure(net.minecraft.network.chat.Component.literal(ex.getMessage()));return 0;
    }}));
 }
 public static int begin(ServerLevel l)throws Exception{
  if(!l.getServer().isSameThread()||JOBS.containsKey(l.getServer()))return 0;
  var g=CapitalInteriorSurvey.geometry(l).orElseThrow();
  var data=CapitalConstruction.surveyData(l);var land=data.recover(g,l.getSeed());
  if(!data.complete||land.isEmpty())throw new IllegalStateException("No verified saved capital");
  var legacy=CapitalInteriorSurvey.assemble(l,g,land);var paths=new TreeSet<Cell>();legacy.plan().gatePaths().values().forEach(paths::addAll);
  var palace=CapitalOrganicStreets.selectPalace(land,g.plaza(),paths);
  var plan=VillageCapitalInteriorPlan.plan(l.getSeed(),land.values(),g.plaza(),legacy.gates(),g.interior()::contains,palace);
  var built=CapitalDistrictLayout.sites(plan,land,palace,l.getSeed());
  var siteMap=new HashMap<Cell,CapitalDistrictLayout.Site>();var closed=new HashSet<Cell>();
  Cell farm=null;
  for(var s:built){closed.addAll(s.parcels());siteMap.put(s.anchor(),s);if(s.place()==Place.FARM)farm=s.anchor();}
  var reserved=new HashSet<Cell>();for(var park:CapitalGardenCourts.plan(land,plan,closed,g.plaza(),farm,l.getSeed()))reserved.add(park.land());
  closed.addAll(reserved);int floor=g.ward().core()-1,grade=floor+1;
  var exits=CapitalExitPlan.make(plan,closed,p->g.baseline().blocks().containsKey(pos(p,grade+5)),
      p->g.ward().contains(p.x()+.5,grade,p.z()+.5),g.plaza(),floor);
  if(exits.size()!=2)throw new IllegalStateException("No two safe new outlets through surveyed curtain "+exits);
  var all=new LinkedHashMap<BlockPos,Directive>();var cache=new HashMap<String,BlockState>();
  for(var e:exits){
   var left=CapitalExitPlan.left(e.outward());
   for(int w=-6;w<=6;w++)for(int k=-3;k<=3;k++){
    var p=CapitalExitPlan.offset(CapitalExitPlan.offset(e.opening(),left,w),e.outward(),k);
    for(int h=0;h<=9;h++){
     var at=pos(p,grade+h);
     var stone=g.baseline().blocks().get(at);
     if(Math.abs(w)<=5&&h<=(Math.abs(w)>=5?5:Math.abs(w)==4?6:7)){
       if(stone!=null)all.put(at,new Directive(at,stone,Blocks.AIR.defaultBlockState(),false));
     }else if(Math.abs(k)==2&&h>0&&((Math.abs(w)==6&&h<=7)||(Math.abs(w)<=5&&h==(Math.abs(w)>=5?6:Math.abs(w)==4?7:8)))){
       if(stone!=null)all.put(at,new Directive(at,stone,Blocks.POLISHED_ANDESITE.defaultBlockState(),false));
     }
    }
   }
   int length=CapitalExitPlan.distance(e.street(),e.outside());
   for(int j=0;j<=length;j++)for(int w=-4;w<=4;w++){
    var p=CapitalExitPlan.offset(CapitalExitPlan.offset(e.street(),e.outward(),j),left,w);
    reserved.add(p.chunk());
    var at=pos(p,floor);all.put(at,new Directive(at,null,Blocks.STONE_BRICKS.defaultBlockState(),true));
   }
  }
  var dense=CapitalDenseDistrictPlan.plan(l.getSeed(),land,plan,built,reserved,g.plaza());
  var lanes=new TreeSet<Cell>(plan.roads().keySet());lanes.addAll(dense.alleys());
  dense.buildings().stream().filter(CapitalDenseDistrictPlan.Plot::passage).map(CapitalDenseDistrictPlan.Plot::land).forEach(lanes::add);
  for(var c:dense.alleys())for(var s:Side.values())if(lanes.contains(c.move(s))){
   for(int k=0;k<=8;k++)for(int n=-1;n<=1;n++){
    var p=switch(s){case NORTH->new P(16*c.x()+8+n,16*c.z()+k);case SOUTH->new P(16*c.x()+8+n,16*c.z()+15-k);
      case WEST->new P(16*c.x()+k,16*c.z()+8+n); case EAST->new P(16*c.x()+15-k,16*c.z()+8+n);};
    var at=pos(p,floor);all.put(at,new Directive(at,null,Blocks.STONE_BRICKS.defaultBlockState(),true));
   }
  }
  for(var parcel:dense.buildings()){
   var prior=siteMap.get(parcel.land());
   var facing=VillageCapitalBlueprints.Facing.valueOf(parcel.facing().name());
   var kind=parcel.passage()?CapitalDenseInfillBlueprints.Variant.SERVICE_PASSAGE:parcel.shop()?CapitalDenseInfillBlueprints.Variant.SHOP_ROW:
        Math.floorMod(CapitalOrganicStreets.noise(l.getSeed(),parcel.land()),4)==0?
        CapitalDenseInfillBlueprints.Variant.SERVICE_PASSAGE:CapitalDenseInfillBlueprints.Variant.ROW_TWO;
   var b=CapitalDenseInfillBlueprints.build(kind,facing,CapitalOrganicStreets.noise(l.getSeed(),parcel.land()));
   var old=prior==null?Map.<BlockPos,BlockState>of():states(l,cache,prior.anchor(),floor,prior.blueprint());
   var next=states(l,cache,parcel.land(),floor,b);
   var changed=new TreeSet<BlockPos>();changed.addAll(old.keySet());changed.addAll(next.keySet());
   for(var at:changed){
    var priorState=old.get(at);
    var finalState=next.get(at);
    if(finalState==null)finalState=at.getY()==floor?Blocks.GRASS_BLOCK.defaultBlockState():Blocks.AIR.defaultBlockState();
    if(!Objects.equals(priorState,finalState))all.put(at,new Directive(at,priorState,finalState,false));
   }
   for(var e:b.entrances()){
    var at=e.approach();var mouth=new P(16*parcel.land().x()+at.x(),16*parcel.land().z()+at.z());
    var first=mouth.step(parcel.facing());var road=first.chunk();
    int centerX=road.x()*16+8,centerZ=road.z()*16+8;
    // The new door joins the live carriageway, not only the nearest parcel seam.
    var current=first;
    while(!current.equals(new P(centerX,centerZ))){
      var atBlock=pos(current,floor);var oldDirective=all.get(atBlock);
      if(oldDirective==null)all.put(atBlock,new Directive(atBlock,null,Blocks.STONE_BRICKS.defaultBlockState(),true));
      boolean alongX=parcel.facing()==Side.EAST||parcel.facing()==Side.WEST;
      P q=alongX&&current.x()!=centerX||!alongX&&current.z()==centerZ?
         new P(current.x()+Integer.signum(centerX-current.x()),current.z()):
         new P(current.x(),current.z()+Integer.signum(centerZ-current.z()));
      current=q;
    }
   }
  }
  var f=VillageCapitalBlueprints.Facing.valueOf(palace.facing().name());
  var oldPalace=states(l,cache,palace.origin(),floor,CapitalPalaceBlueprint.build(f));
  var upgraded=states(l,cache,palace.origin(),floor,CapitalPalaceInfill.build(f));
  for(var p:upgraded.entrySet())all.put(p.getKey(),new Directive(p.getKey(),oldPalace.get(p.getKey()),p.getValue(),false));
  var grouped=new TreeMap<Cell,List<Directive>>();
  for(var d:all.values()){
    var p=d.p;if(!g.ward().contains(p.getX()+.5,p.getY()+.5,p.getZ()+.5))throw new IllegalStateException("Expansion outside territory "+p);
    grouped.computeIfAbsent(new Cell(p.getX()>>4,p.getZ()>>4),k->new ArrayList<>()).add(d);
  }
  grouped.values().forEach(xs->xs.sort(Comparator.<Directive>comparingInt(d->d.next.isAir()?0:1)
      .thenComparingInt(d->d.next.isAir()?-d.p.getY():d.p.getY()).thenComparing(Directive::p)));
  int n=(int)dense.buildings().stream().filter(x->!x.renewal()).count(),r=dense.buildings().size()-n;
  JOBS.put(l.getServer(),new Job(l,g,new ArrayList<>(grouped.entrySet()),exits,n,r,palace.origin()));
  LOG.info("GODONE_DENSE_PLAN exits={} infill={} renewals={} newAlleys={} groups={} changed={}",
       exits,n,r,dense.alleys().size(),grouped.size(),all.size());
  return grouped.size();
 }
 private static Map<BlockPos,BlockState> states(ServerLevel l,Map<String,BlockState> cache,Cell chunk,int floor,VillageCapitalBlueprints.Blueprint b)throws Exception{
  var out=new LinkedHashMap<BlockPos,BlockState>();
  for(var c:b.cells()){
   var s=cache.get(c.blockState());if(s==null){s=BlockStateParser.parseForBlock(l.registryAccess().lookupOrThrow(Registries.BLOCK),c.blockState(),false).blockState();cache.put(c.blockState(),s);}
   var p=c.pos();out.put(new BlockPos(chunk.x()*16+p.x(),floor+p.y(),chunk.z()*16+p.z()),s);
  }
  return out;
 }
 private static BlockPos pos(P p,int y){return new BlockPos(p.x(),y,p.z());}
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
  var j=JOBS.get(e.getServer());if(j==null)return;
  try{if(j.tick()){j.drop();JOBS.remove(e.getServer());}}catch(Exception ex){j.drop();JOBS.remove(e.getServer());LOG.error("GODONE_DENSE_STOP index="+j.i,ex);}
 }
 @SubscribeEvent public static void stop(ServerStoppingEvent e){var j=JOBS.remove(e.getServer());if(j!=null)j.drop();}
 private static final class Job {
  final ServerLevel l;final CapitalInteriorSurvey.Geometry g;final List<Map.Entry<Cell,List<Directive>>> groups;
  final List<CapitalExitPlan.Exit> gates;final int plots,replacements;final Cell palace;
  boolean check=true;int i,wait,changed;ChunkPos loaded;
  Job(ServerLevel l,CapitalInteriorSurvey.Geometry g,List<Map.Entry<Cell,List<Directive>>> a,List<CapitalExitPlan.Exit> b,int p,int r,Cell c){
     this.l=l;this.g=g;groups=a;gates=b;plots=p;replacements=r;palace=c;
  }
  void drop(){if(loaded!=null){l.getChunkSource().removeRegionTicket(TICKET,loaded,0,loaded.toLong());loaded=null;}}
  boolean tick(){
   if(i>=groups.size()){
    if(check){LOG.info("GODONE_DENSE_PREFLIGHT parcels={}",groups.size());check=false;i=0;return false;}
    CapitalAuxiliaryGates.get(l).finished(gates.stream().map(CapitalExitPlan.Exit::gate).toList());
    dev.realwalkers.CityGateGuards.refreshCapitalPosts();
    l.getServer().saveEverything(true,false,true);
    result=new Result(l.getServer(),gates.size(),plots,replacements,palace);
    CapitalBuildPipeline.completed(l,CapitalBuildPipeline.Stage.DENSITY_AND_GATES);
                LOG.info("GODONE_DENSE_SAVED gates={} plots={} renewals={} placed={}",gates.size(),plots,replacements,changed);
    return true;
   }
   var group=groups.get(i);var c=group.getKey();
   if(loaded==null){loaded=new ChunkPos(c.x(),c.z());l.getChunkSource().addRegionTicket(TICKET,loaded,0,loaded.toLong());}
   if(l.getChunkSource().getChunkNow(c.x(),c.z())==null){if(++wait>600)throw new IllegalStateException("Chunk load failure");return false;}
   wait=0;var edits=new ArrayList<Change>();
   for(var q:group.getValue()){
    var before=l.getBlockState(q.p);
    if(before.equals(q.next))continue;
    if(q.paving){
      if(before.is(Blocks.BRICKS)||before.is(Blocks.SPRUCE_PLANKS)||before.is(Blocks.OAK_PLANKS))continue;
      if(CapitalInteriorSurvey.isKnownGround(before)&&l.isEmptyBlock(q.p.above())&&l.isEmptyBlock(q.p.above(2))){
        edits.add(new Change(q.p,before,q.next));continue;
      }
      // A solid spot on the main route can belong to the documented curtain; its clearance is handled above grade.
      if(g.baseline().blocks().containsKey(q.p.above()))continue;
      throw new IllegalStateException("Existing structure on new exit or frontage at "+q.p+" "+before);
    }
    boolean owned=q.before!=null&&(before.equals(q.before)||before.is(q.before.getBlock())&&
      (before.getBlock() instanceof net.minecraft.world.level.block.DoorBlock||before.getBlock() instanceof net.minecraft.world.level.block.BedBlock));
    var tile=l.getBlockEntity(q.p);
    if(tile instanceof Container container&&!container.isEmpty())throw new IllegalStateException("Protected inventory "+q.p);
    if(!owned){
      if(tile!=null)throw new IllegalStateException("Protected property "+q.p);
      var floor=g.ward().core()-1;
      if(q.p.getY()==floor? !CapitalInteriorSurvey.isKnownGround(before)&&!before.is(Blocks.BRICKS) :
          !before.isAir()&&!before.is(Blocks.SHORT_GRASS)&&!before.is(Blocks.FERN))
       throw new IllegalStateException("Non-generated property "+q.p+" "+before+" expected "+q.before+" next "+q.next);
    }
    edits.add(new Change(q.p,before,q.next));
   }
   if(!check){
    int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE,k=0;
    try{for(var edit:edits){if(!l.setBlock(edit.p,edit.next,flags))throw new IllegalStateException("Unable to write "+edit.p);k++;}}
    catch(RuntimeException ex){for(int n=k-1;n>=0;n--){var edit=edits.get(n);l.setBlock(edit.p,edit.old,flags);}throw ex;}
    changed+=edits.size();
   }
   i++;drop();return false;
  }
 }
}
