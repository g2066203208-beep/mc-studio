package dev.realwalkers;

import dev.realwalkers.territory.*;
import dev.realwalkers.worldgen.CityFirstGenerator;
import java.util.*;
import java.nio.charset.StandardCharsets;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Admissions are capped by real workstations and a distinct unoccupied bedroom. */
@EventBusSubscriber(modid="realwalkers")
public final class SpringNeighborhood extends SavedData {
 private static final String CITY="realm_001";
 private static final Factory<SpringNeighborhood> FACTORY=new Factory<>(SpringNeighborhood::new,SpringNeighborhood::load,null);
 private final Set<String> issued=new HashSet<>();
 private record Job(String key,String name,TownResidentDay.Role role,BlockPos work,BlockPos supply,BlockPos delivery,BlockPos rest,List<BlockPos> crop){}
 @SubscribeEvent public static void tick(ServerTickEvent.Post evt){
  var server=evt.getServer();if(server.getTickCount()%80!=0)return;
  var l=server.overworld();
  if(!(l.getChunkSource().getGenerator() instanceof CityFirstGenerator g)||
      l.players().stream().noneMatch(p->CITY.equals(WantedWarrants.location(l,p.blockPosition()))))return;
  var db=l.getDataStorage().computeIfAbsent(FACTORY,"godone_spring_neighborhood");
  var workplaces=g.marketWorkplaces(l.getSeed(),CITY);
  int marketStaff=Math.min(6,workplaces.size()/2);
  if(db.issued.size()>=4+marketStaff)return;
  var ag=g.agriculture(l.getSeed(),CITY).orElse(null);var market=g.marketSite(l.getSeed(),CITY).orElse(null);
  var inn=g.innSite(l.getSeed(),CITY).orElse(null);
  if(market==null)return;
  var granary=ag==null?null:ag.granary();
  var warehouse=granary!=null&&l.hasChunkAt(granary)&&l.getBlockEntity(granary) instanceof BarrelBlockEntity?near(l,granary,2):null;
  var foods=new ArrayList<Job>();var used=new HashSet<BlockPos>();
  for(int n=0;warehouse!=null&&n<2;n++){
   var field=ag.fields();
   var crops=new LinkedHashSet<BlockPos>();BlockPos stand=null;
   for(var current:BlockPos.withinManhattan(field,31,0,31)){
    if(stand!=null)break;
    var at=current.immutable();
    if(used.stream().anyMatch(q->q.closerThan(at,9))||!CityPatrols.walkable(l,at)||!inTown(l,at))continue;
    for(var sample:BlockPos.withinManhattan(at,3,0,3)){
     if(sample.distManhattan(at)<=3&&l.hasChunkAt(sample)&&l.getBlockState(sample).is(Blocks.WHEAT))crops.add(sample.immutable());
    }
    if(crops.size()>=4)stand=at;
    else crops.clear();
   }
   if(stand==null)break;
   used.add(stand);
   foods.add(new Job("grain-"+n,"麦田农工",TownResidentDay.Role.FARMER,stand,granary,granary,warehouse,List.copyOf(crops).subList(0,Math.min(20,crops.size()))));
  }
  var center=market.entrance().relative(market.inward(),12);
  for(var raw:BlockPos.withinManhattan(center,18,0,18)){
   var table=raw.immutable();
   if(!l.hasChunkAt(table)||!l.getBlockState(table).is(Blocks.CRAFTING_TABLE)||!inTown(l,table))continue;
   var work=near(l,table,1);if(work==null)continue;
   BlockPos bin=null;
   for(var s:BlockPos.withinManhattan(table,5,0,5))if(table.distManhattan(s)<=5&&l.hasChunkAt(s)&&l.getBlockEntity(s) instanceof BarrelBlockEntity){bin=s.immutable();break;}
   if(bin==null)continue;
   var delivery=near(l,bin,1);if(delivery==null)continue;
   foods.add(new Job("bread","市集面包师",TownResidentDay.Role.TRADESPERSON,work,bin,bin,delivery,List.of()));
   if(warehouse!=null)foods.add(new Job("wheat-haul","粮仓送麦伙计",TownResidentDay.Role.PORTER,delivery,granary,bin,warehouse,List.of()));
   break;
  }
  // Evenly staffed fronts, with separate real beds. Never fabricate stock or displace a player plot.
  if(marketStaff>0){
   var fronts=new ArrayList<>(workplaces);
   // Keep stable stall IDs across chunk loading; a participating baker can share the room.
   // Place the merchant at the front, leaving the baker's adjacent workbench free.
   for(int i=0;i<marketStaff;i++){
    var shop=fronts.get(((2*i+1)*fronts.size())/(2*marketStaff));
    if(!CityPatrols.walkable(l,shop.counter())||!CityPatrols.walkable(l,shop.stockStand())||
       !l.hasChunkAt(shop.stock())||!(l.getBlockEntity(shop.stock()) instanceof BarrelBlockEntity)||
       !l.getBlockState(shop.table()).is(Blocks.CRAFTING_TABLE))continue;
    foods.add(new Job("market-clerk-"+i,"市集摊主",TownResidentDay.Role.SHOPKEEPER,shop.counter(),
      shop.stock(),shop.table(),shop.stockStand(),List.of()));
   }
  }
  var reserved=TownChunkRoster.reservedHomes(l);
  for(var a:GodoneOriginSpawn.data(l).arrivals.values())if(a.bed()!=null)reserved.add(a.bed());
  var usedChunks=new HashSet<ChunkPos>();
  for(var bed:reserved)usedChunks.add(new ChunkPos(bed));
  var beds=g.homeBeds(l.getSeed(),CITY);
  var lunch=inn==null?null:near(l,inn.door(),4);
  for(var j:foods){
   if(db.issued.contains(j.key()))continue;
   var homes=beds.stream().filter(b->!usedChunks.contains(new ChunkPos(b))&&
      !PlayerLandRegistry.reservedForPlayers(l,new ChunkPos(b))&&CityPatrols.loaded(l,b))
      .sorted(Comparator.comparingDouble(b->b.distSqr(j.work()))).limit(12).toList();
   for(var bed:homes){
    var home=GodoneOriginSpawn.verifiedHome(l,bed,CITY,reserved);if(home==null)continue;
    var w=Walkers.TYPE.get().create(l);if(w==null)return;
    var v=Vec3.atBottomCenterOf(home.spawn());w.moveTo(v.x,v.y,v.z,0,0);
    w.setUUID(UUID.nameUUIDFromBytes(("godone/community/"+l.getSeed()+"/"+j.key()).getBytes(StandardCharsets.UTF_8)));
    if(l.getEntity(w.getUUID())!=null)continue;
    w.assignSocial(CITY,"reserved");w.setPersistenceRequired();
    w.setCustomName(Component.literal(j.name()));w.getPersistentData().putBoolean("GodoneSpringResident",true);
    var meal=j.role()==TownResidentDay.Role.PORTER?warehouse:lunch!=null?lunch:home.spawn();
    if(!l.noCollision(w,w.getBoundingBox())||!TownResidentDay.bind(l,w,new TownResidentDay.Assignment(CITY,j.role(),bed,home.spawn(),j.work(),meal,j.rest(),j.crop(),j.supply(),j.delivery())))continue;
    if(!l.addFreshEntity(w)){TownChunkRoster.releaseHome(l,w.getUUID());continue;}
    db.issued.add(j.key());db.setDirty();
    System.out.println("GODONE_NEIGHBORHOOD_MOVED_IN job="+j.key()+" home="+bed+" workplace="+j.work());return;
   }
  }
 }
 private static boolean inTown(ServerLevel l,BlockPos p){return CITY.equals(WantedWarrants.location(l,p));}
 private static BlockPos near(ServerLevel l,BlockPos p,int r){
  for(var raw:BlockPos.withinManhattan(p,r,0,r)){
   if(p.distManhattan(raw)>r)continue;
   if(CityPatrols.walkable(l,raw)&&l.isEmptyBlock(raw)&&l.isEmptyBlock(raw.above())&&inTown(l,raw))return raw.immutable();
  }
  return null;
 }
 private static SpringNeighborhood load(CompoundTag tag,HolderLookup.Provider provider){
  var result=new SpringNeighborhood();for(var key:tag.getList("Issued",Tag.TAG_STRING))result.issued.add(key.getAsString());return result;
 }
 @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){
  var keys=new ListTag();issued.stream().sorted().map(StringTag::valueOf).forEach(keys::add);tag.put("Issued",keys);return tag;
 }
}
