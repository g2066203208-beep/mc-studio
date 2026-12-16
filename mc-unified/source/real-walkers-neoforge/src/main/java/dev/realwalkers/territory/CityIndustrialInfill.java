package dev.realwalkers.territory;
import java.util.*;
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
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** Places new industrial frontages only on untouched, certified factory-neighbour parcels. */
@EventBusSubscriber(modid="realwalkers")
public final class CityIndustrialInfill {
 private CityIndustrialInfill(){}
 private static final Map<MinecraftServer,Job> JOBS=new IdentityHashMap<>();
 private static final TicketType<Long> TICKET=TicketType.create("godone_industrial_infill",Long::compareTo);
 private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
 public static boolean running(MinecraftServer s){return JOBS.containsKey(s);}
 public static int start(ServerLevel l,CityProfileBinding binding,Set<Cell> interior,int floor,Set<Cell> doNotBuild){
  if(!l.getServer().isSameThread()||running(l.getServer())||interior.isEmpty()||interior.size()>640||
    !binding.profile().id().equals("godone:mechanical_city"))return 0;
  var owned=ProfiledCityConstruction.savedPlots(l,binding.claimId());
  if(owned.isEmpty())return 0;
  var skip=new HashSet<Cell>(doNotBuild);skip.addAll(owned.keySet());
  // Leave the loaded factory and warehouse's immediate logistics area untouched; fill one street over.
  for(var e:owned.entrySet())if(e.getValue()==Place.WAREHOUSE)for(var side:Side.values())skip.add(e.getKey().move(side));
  var sites=interior.stream().filter(c->!skip.contains(c)).filter(c->owned.entrySet().stream().anyMatch(e->
      e.getValue()==Place.WORKSHOP&&CapitalOrganicStreets.distance(e.getKey(),c)<=2)).sorted().toList();
  JOBS.put(l.getServer(),new Job(l,binding.claimId(),Set.copyOf(interior),floor,sites));return sites.size();
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
  var j=JOBS.get(e.getServer());if(j==null)return;
  try{if(j.tick()){j.release();JOBS.remove(e.getServer());}}
  catch(Exception x){j.release();JOBS.remove(e.getServer());LOG.error("GODONE_INDUSTRIAL_INFILL_STOP",x);}
 }
 @SubscribeEvent public static void stop(ServerStoppingEvent e){var j=JOBS.remove(e.getServer());if(j!=null)j.release();}
 private record Change(BlockPos p,BlockState was,BlockState now){}
 private static final class Job{
  final ServerLevel l;final String city;final Set<Cell> interior;final int y;final List<Cell> sites;
  final Set<ChunkPos> tickets=new HashSet<>();final Map<String,BlockState> states=new HashMap<>();
  int i,n,edits,wait;
  Job(ServerLevel l,String city,Set<Cell> inside,int y,List<Cell> sites){this.l=l;this.city=city;interior=inside;this.y=y;this.sites=sites;}
  void release(){for(var c:tickets)l.getChunkSource().removeRegionTicket(TICKET,c,0,c.toLong());tickets.clear();}
  boolean load(Cell p){
   var c=new ChunkPos(p.x(),p.z());
   if(tickets.add(c))l.getChunkSource().addRegionTicket(TICKET,c,0,c.toLong());
   return l.getChunkSource().getChunkNow(c.x,c.z)!=null;
  }
  boolean tick()throws Exception{
   if(i==sites.size()){
    l.getServer().saveEverything(true,false,true);
    LOG.info("GODONE_INDUSTRIAL_INFILL_SAVED city={} servicedPlots={} blocks={}",city,n,edits);return true;
   }
   var c=sites.get(i);boolean ready=load(c);
   for(var s:Side.values())if(interior.contains(c.move(s)))ready&=load(c.move(s));
   if(!ready){if(++wait>500)throw new IllegalStateException("industrial parcel did not load");return false;}
   wait=0;i++;
   if(untouched(c)){
    for(var side:Side.values())if(interior.contains(c.move(side))&&apply(c,side)){n++;break;}
   }
   release();return false;
  }
  BlockPos at(Cell c,int x,int h,int z){return new BlockPos(c.x()*16+x,y+h,c.z()*16+z);}
  boolean untouched(Cell c){
   for(int x=0;x<16;x++)for(int z=0;z<16;z++){
    var p=at(c,x,0,z);if(!l.getBlockState(p).is(Blocks.GRASS_BLOCK)||l.getBlockEntity(p)!=null)return false;
    for(int h=1;h<=23;h++)if(!l.isEmptyBlock(p.above(h)))return false;
   }
   return true;
  }
  boolean road(BlockPos p){
   var s=l.getBlockState(p);
   return (s.is(Blocks.COBBLESTONE)||s.is(Blocks.STONE_BRICKS)||s.is(Blocks.POLISHED_ANDESITE)||s.is(Blocks.PACKED_MUD))&&
    l.isEmptyBlock(p.above())&&l.isEmptyBlock(p.above(2));
  }
  boolean apply(Cell c,Side side)throws Exception{
   var f=VillageCapitalBlueprints.Facing.valueOf(side.name());
   long seed=l.getSeed()^c.hashCode();
   var kind=Math.floorMod(seed,3)==0?CapitalMechanicalKit.Kind.WAREHOUSE:CapitalMechanicalKit.Kind.FACTORY;
   var shape=CapitalMechanicalKit.build(kind,f,seed);
   if(shape.height()>24||shape.entrances().isEmpty())return false;
   var connectors=new LinkedHashMap<BlockPos,Change>();
   for(var e:shape.entrances()){
    var p=e.approach();var end=at(c,p.x(),0,p.z());boolean met=false;
    for(int a=1;a<=12;a++){
      var probe=end.offset(a*side.dx,0,a*side.dz);
      if(road(probe)){met=true;break;}
      for(int off=-1;off<=1;off++){
        var node=probe.offset(side.dz*off,0,side.dx*off);
        var old=l.getBlockState(node);
        if(road(node))continue;
        if(!old.is(Blocks.GRASS_BLOCK)||l.getBlockEntity(node)!=null||
          !l.isEmptyBlock(node.above())||!l.isEmptyBlock(node.above(2))||!interior.contains(c.move(side)))return false;
        connectors.put(node,new Change(node,old,Blocks.COBBLESTONE.defaultBlockState()));
      }
    }
    if(!met)return false;
   }
   var changes=new ArrayList<Change>();
   for(var b:shape.cells()){
    var p=b.pos();var world=at(c,p.x(),p.y(),p.z());var old=l.getBlockState(world);
    var now=states.get(b.blockState());
    if(now==null){now=BlockStateParser.parseForBlock(l.registryAccess().lookupOrThrow(Registries.BLOCK),b.blockState(),false).blockState();states.put(b.blockState(),now);}
    if(now!=old)changes.add(new Change(world,old,now));
   }
   changes.addAll(connectors.values());
   var done=new ArrayList<Change>();
   for(var m:changes){
    if(l.getBlockState(m.p)!=m.was||!l.setBlock(m.p,m.now,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE)){
     for(var d:done.reversed())l.setBlock(d.p,d.was,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
     return false;
    }
    done.add(m);
   }
   if(changes.isEmpty())return false;
   ProfiledCityConstruction.recordAdditionalPlot(l,city,c,kind==CapitalMechanicalKit.Kind.FACTORY?Place.WORKSHOP:Place.WAREHOUSE);
   edits+=changes.size();
   LOG.info("GODONE_INDUSTRIAL_INFILL_PLOT city={} plot={} use={}",city,c,kind);
   return true;
  }
 }
}
