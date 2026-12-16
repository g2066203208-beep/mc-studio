package dev.realwalkers.territory;

import java.util.*;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.DoorBlock;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.realwalkers.territory.CapitalShoulderInfill.*;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** Builds only verified surplus frontages; retains pedestrian continuity and all booked vehicle space. */
@EventBusSubscriber(modid="realwalkers")
public final class CapitalMinorStreetStage {
 private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
 private static final TicketType<Long> TICKET=TicketType.create("godone_minor_streets",Long::compareTo);
 private static final Map<MinecraftServer,Job> JOBS=new IdentityHashMap<>();
 private CapitalMinorStreetStage(){}
 static boolean running(MinecraftServer s){return JOBS.containsKey(s);}
 static int begin(ServerLevel l){
  if(!l.getServer().isSameThread()||running(l.getServer()))return 0;
  var g=CapitalInteriorSurvey.geometry(l).orElseThrow();
  var data=CapitalConstruction.surveyData(l);
  var rows=data.recover(g,l.getSeed());
  if(!data.complete||rows.isEmpty())throw new IllegalStateException("missing saved town survey");
  var old=CapitalInteriorSurvey.assemble(l,g,rows);
  var main=new TreeSet<Cell>();old.plan().gatePaths().values().forEach(main::addAll);
  var royal=CapitalOrganicStreets.selectPalace(rows,g.plaza(),main);
  var plan=VillageCapitalInteriorPlan.plan(l.getSeed(),rows.values(),g.plaza(),old.gates(),g.interior()::contains,royal);
  plan.gatePaths().values().forEach(main::addAll);
  main.add(g.plaza());
  main.add(royal.approach());
  var reserved=new HashSet<Cell>(plan.keptOpen());
  reserved.addAll(royal.grounds());
  var listed=CapitalDistrictLayout.sites(plan,rows,royal,l.getSeed());
  var occupied=new HashSet<Cell>();Cell farm=null;
  for(var site:listed){
   occupied.addAll(site.parcels());
   if(site.place()==Place.FARM)farm=site.anchor();
  }
  for(var rest:CapitalGardenCourts.plan(rows,plan,occupied,g.plaza(),farm,l.getSeed()))reserved.add(rest.land());
  for(var row:rows.values())if(row.use()==Use.PROTECTED||row.use()==Use.PLAZA)reserved.add(row.cell());
  var safeEdges=new ArrayList<Point>();
  for(var r:plan.roads().values())if(r.clearWidth()>5||main.contains(r.cell()))main.add(r.cell());
  for(var c:main)for(int j=0;j<16;j++)for(int i=0;i<16;i++)
   if(i==0||j==0||i==15||j==15)safeEdges.add(new Point(c.x()*16+i,c.z()*16+j));
  var roads=plan.roads().values().stream()
   .filter(r->r.clearWidth()==5&&!main.contains(r.cell())&&!reserved.contains(r.cell())&&g.interior().contains(r.cell()))
   .filter(r->r.joins().equals(Set.of(Side.NORTH,Side.SOUTH))||r.joins().equals(Set.of(Side.EAST,Side.WEST)))
   .sorted(Comparator.comparing(Road::cell)).toList();
  JOBS.put(l.getServer(),new Job(l,g,roads,main,safeEdges,reserved));
  return roads.size();
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
  var j=JOBS.get(e.getServer());if(j==null)return;
  try{if(j.tick()){j.drop();JOBS.remove(e.getServer());}}
  catch(RuntimeException ex){j.drop();JOBS.remove(e.getServer());LOG.error("GODONE_MINOR_STREETS_STOP",ex);}
 }
 @SubscribeEvent public static void stop(ServerStoppingEvent e){var j=JOBS.remove(e.getServer());if(j!=null)j.drop();}
 private static final class Job {
  final ServerLevel l;final CapitalInteriorSurvey.Geometry g;final List<Road> roads;
  final Set<Cell> main,reserved;final List<Point> trace;final Set<ChunkPos> held=new HashSet<>();
  final int y;int i,wait,houses,lanes,stone;
  Job(ServerLevel l,CapitalInteriorSurvey.Geometry g,List<Road> roads,Set<Cell> main,List<Point> trace,Set<Cell> reserved){
   this.l=l;this.g=g;this.roads=roads;this.main=main;this.trace=trace;this.reserved=reserved;y=g.ward().core()-1;
  }
  void drop(){for(var c:held)l.getChunkSource().removeRegionTicket(TICKET,c,0,c.toLong());held.clear();}
  boolean tick(){
   if(i==roads.size()){
    l.getServer().saveEverything(true,false,true);
    CapitalBuildPipeline.completed(l,CapitalBuildPipeline.Stage.MINOR_STREETS);
    LOG.info("GODONE_MINOR_STREETS_SAVED houses={} lanes={} pavingEdits={}",houses,lanes,stone);return true;
   }
   var road=roads.get(i);var c=road.cell();
   boolean ns=road.joins().contains(Side.NORTH);
   boolean ready=true;
   for(int u=-1;u<=1;u++)for(int v=-1;v<=1;v++){
    var at=new Cell(c.x()+u,c.z()+v);if(!g.interior().contains(at))continue;
    var cp=new ChunkPos(at.x(),at.z());
    if(held.add(cp))l.getChunkSource().addRegionTicket(TICKET,cp,0,cp.toLong());
    ready &= l.getChunkSource().getChunkNow(cp.x,cp.z)!=null;
   }
   if(!ready){if(++wait>600)throw new IllegalStateException("pedestrian street chunks not loaded");return false;}
   var within=(BiPredicate<Integer,Integer>)(a,b)->{
     var p=new Cell(a>>4,b>>4);
     return g.interior().contains(p)&&!main.contains(p)&&!reserved.contains(p)&&g.ward().contains(a+.5,y,b+.5);
   };
   int x=c.x()*16,z=c.z()*16;
   int offset=5;
   var lane=ns?new Rect(x+offset,z,5,16):new Rect(x,z+offset,16,5);
   var shoulder=new Shoulder(c.toString(),new Rect(x,z,16,16),lane,ns?Along.NORTH_SOUTH:Along.WEST_EAST);
   if(!trace.isEmpty()){
    boolean first=offset==6;
    var r=ns?new Rect(x+(first?0:10),z+2,6,12):new Rect(x+2,z+(first?0:10),12,6);
    var face=ns?(first?Face.EAST:Face.WEST):(first?Face.SOUTH:Face.NORTH);
    var door=ns?new Point(x+(first?6:9),z+7):new Point(x+7,z+(first?6:9));
    if(!hasDoorAround(r)){
     var result=CapitalShoulderNative.apply(l,List.of(shoulder),trace,List.of(),new Candidate(shoulder.id(),r,door,face,2),
       y,2,l.getSeed()^c.hashCode(),within);
     if(result.applied())houses++;
    }
   }
   int count=CapitalLaneRegrade.pave(l,lane,ns,y,within);
   if(count>0){lanes++;stone+=count;}
   i++;wait=0;drop();return false;
  }
  boolean hasDoorAround(Rect r){
   for(int x=r.x()-2;x<=r.east()+2;x++)for(int z=r.z()-2;z<=r.south()+2;z++){
    var c=l.getChunkSource().getChunkNow(x>>4,z>>4);if(c==null)return true;
    for(int h=y+1;h<=y+2;h++)if(c.getBlockState(new BlockPos(x,h,z)).getBlock() instanceof DoorBlock)return true;
   }
   return false;
  }
 }
}
