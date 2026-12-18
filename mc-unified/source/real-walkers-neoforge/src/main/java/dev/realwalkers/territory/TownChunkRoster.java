package dev.realwalkers.territory;

import java.util.*;
import dev.realwalkers.Walker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.saveddata.SavedData;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** City membership and work allocation belong to surveyed 16x16 chunks. Beds are addressable endpoints. */
public final class TownChunkRoster extends SavedData {
 private static final Factory<TownChunkRoster> FACTORY=new Factory<>(TownChunkRoster::new,TownChunkRoster::load,null);
 private static final String ID="realm_001";
 private record Address(long home,long job,long bed,String role){}
 private final Map<Long,String> zoning=new TreeMap<>();
 private final Map<UUID,Address> residents=new HashMap<>();
 public static int survey(ServerLevel l){
  if(!l.getServer().isSameThread())return 0;
  var data=index(l);
  var g=CapitalInteriorSurvey.geometry(l).orElse(null);
  if(g==null)return 0;
  if(!data.zoning.isEmpty()&&data.zoning.size()==g.interior().size())return data.zoning.size();
  var raw=CapitalConstruction.surveyData(l);var terrain=raw.recover(g,l.getSeed());
  if(!raw.complete||terrain.isEmpty())return 0;
  var plan=CapitalInteriorSurvey.assemble(l,g,terrain);
  var lots=new HashMap<Cell,Place>();plan.plan().lots().forEach((p,k)->lots.put(p,k.place()));
  var sites=CapitalCivicConstruction.saved(l);
  var golden=sites.get(CapitalCivicPlacementPlan.Use.GOLDEN_WHEAT);
  data.zoning.clear();
  for(var c:g.interior()){
   String z=lots.containsKey(c)?lots.get(c).name():(plan.plan().roads().containsKey(c)?"ROAD":"OPEN");
   if(golden!=null&&golden.x()==c.x()&&golden.z()==c.z())z=Place.SHOPHOUSE.name();
   data.zoning.put(ChunkPos.asLong(c.x(),c.z()),z);
  }
  data.setDirty();
  LOG.info("GODONE_CHUNK_ROSTER_SURVEY city={} chunks={} occupancy{}",ID,data.zoning.size(),data.residents.size());
  return data.zoning.size();
 }
 private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
 static boolean reserve(ServerLevel l,Walker resident,TownResidentDay.Assignment a){
  if(!l.getServer().isSameThread()||!ID.equals(a.city()))return false;
  if(l.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator g){
   if(!g.homeBeds(l.getSeed(),a.city()).contains(a.bed()))return false;
   return saveAddress(index(l),resident,a);
  }
  if(survey(l)==0)return false;
  var data=index(l);long home=new ChunkPos(a.bed()).toLong(), job=new ChunkPos(a.workStand()).toLong();
  if(!data.zoning.containsKey(home)||!data.zoning.containsKey(job)||home!=new ChunkPos(a.homeStand()).toLong())return false;
  if(!(l.getBlockState(a.bed()).getBlock() instanceof BedBlock))return false;
  String use=data.zoning.get(job);
  // Pre-existing buildings may have been converted since the baseline plan. Use physical endpoints before promoting a role.
  if(a.role()==TownResidentDay.Role.FARMER&&a.field().stream().noneMatch(q->new ChunkPos(q).toLong()==job&&
    l.hasChunkAt(q)&&l.getBlockState(q).getBlock() instanceof net.minecraft.world.level.block.CropBlock))return false;
  if(a.role()==TownResidentDay.Role.SHOPKEEPER&&!Place.SHOPHOUSE.name().equals(use)&&!Place.MARKET.name().equals(use))return false;
  if(a.role()==TownResidentDay.Role.PORTER&&!data.zoning.containsKey(new ChunkPos(a.supply()).toLong()))return false;
  return saveAddress(data,resident,a);
 }
 public static Set<BlockPos> reservedHomes(ServerLevel l){
  var beds=new HashSet<BlockPos>();
  for(var r:index(l).residents.values())beds.add(BlockPos.of(r.bed));
  return beds;
 }
 public static void releaseHome(ServerLevel l,UUID owner){
  var data=index(l);if(data.residents.remove(owner)!=null)data.setDirty();
 }
 private static boolean saveAddress(TownChunkRoster data,Walker resident,TownResidentDay.Assignment a){
  var home=new ChunkPos(a.bed()).toLong();var job=new ChunkPos(a.workStand()).toLong();
  var next=new Address(home,job,a.bed().asLong(),a.role().name());
  for(var item:data.residents.entrySet())if(!item.getKey().equals(resident.getUUID())&&item.getValue().bed==next.bed)return false;
  var previous=data.residents.put(resident.getUUID(),next);
  if(!next.equals(previous)){data.setDirty();LOG.info("GODONE_CHUNK_ROSTER_RESERVATION uuid={} home={} work={} role={}",resident.getUUID(),new ChunkPos(home),new ChunkPos(job),next.role);}
  return true;
 }
 private static TownChunkRoster index(ServerLevel l){return l.getDataStorage().computeIfAbsent(FACTORY,"godone_village_chunk_roster");}
 private static TownChunkRoster load(CompoundTag n,HolderLookup.Provider p){
  var d=new TownChunkRoster();
  for(Tag t:n.getList("Zones",Tag.TAG_COMPOUND)){var v=(CompoundTag)t;d.zoning.put(v.getLong("Chunk"),v.getString("Use"));}
  for(Tag t:n.getList("Residents",Tag.TAG_COMPOUND)){var v=(CompoundTag)t;if(v.hasUUID("Who"))d.residents.put(v.getUUID("Who"),new Address(v.getLong("Home"),v.getLong("Job"),v.getLong("Bed"),v.getString("Role")));}
  return d;
 }
 @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider p){
  var z=new ListTag();zoning.forEach((c,use)->{var v=new CompoundTag();v.putLong("Chunk",c);v.putString("Use",use);z.add(v);});
  var r=new ListTag();residents.forEach((id,a)->{var v=new CompoundTag();v.putUUID("Who",id);v.putLong("Home",a.home);v.putLong("Job",a.job);v.putLong("Bed",a.bed);v.putString("Role",a.role);r.add(v);});
  n.put("Zones",z);n.put("Residents",r);return n;
 }
}
