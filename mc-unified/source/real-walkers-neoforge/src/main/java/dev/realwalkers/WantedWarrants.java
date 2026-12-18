package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.entity.Entity;

final class WantedWarrants extends SavedData {
 record Seal(UUID target,String issuer,int flag,int reward){}
 record Post(UUID caseId,String territory,BlockPos position){}
 static final Factory<WantedWarrants> FACTORY=new Factory<>(WantedWarrants::new,WantedWarrants::load,null);
 final Map<UUID,Seal> seals=new LinkedHashMap<>();
 final Map<UUID,Post> posted=new LinkedHashMap<>();
 final Set<UUID> claimed=new HashSet<>();
 static WantedWarrants get(ServerLevel l){return l.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY,"godone_sealed_notices");}
 static String location(ServerLevel l,BlockPos p){
  if(l!=l.getServer().overworld())return "";
  return SettlementMap.get(l).settlementAt(new ChunkPos(p)).orElse("");
 }
 static int banner(ServerLevel l,String issuer){
  return dev.realwalkers.territory.TerritoryHundredRuntime.claims(l.getServer()).stream().filter(c->c.id().equals(issuer)).mapToInt(c->c.banner()).findFirst().orElse(0);
 }
 static UUID sign(ServerPlayer officer,String issuer,Entity person,int reward){
  return signId(officer,issuer,person.getUUID(),reward);
 }
 static UUID signId(ServerPlayer officer,String issuer,UUID person,int reward){
  var l=officer.serverLevel();int flag=banner(l,issuer);
  if(flag<1||!issuer.equals(location(l,officer.blockPosition()))||!officer.hasPermissions(2)
      ||!JusticeDesk.canSignHere(l,issuer,officer.blockPosition())
      ||!CityGateInspection.Ledger.forLevel(l.getServer().overworld()).wanted(issuer,person))return null;
  var db=get(l);
  for(var e:db.seals.entrySet())if(e.getValue().issuer.equals(issuer)&&e.getValue().target.equals(person))
   return !db.claimed.contains(e.getKey())&&e.getValue().reward==reward?e.getKey():null;
  if(db.seals.size()>=4096||reward<0||reward>64)return null;
  if(reward>0){var coin=coin();if(coin==null||officer.getInventory().countItem(coin)<reward)return null;
   var bag=officer.getInventory();
   int due=reward;for(int i=0;i<bag.getContainerSize()&&due>0;i++){var st=bag.getItem(i);if(!st.is(coin))continue;int n=Math.min(st.getCount(),due);bag.removeItem(i,n);due-=n;}if(due!=0)throw new IllegalStateException("Budget changed on server thread");
   bag.setChanged();
  }
  var id=UUID.randomUUID();db.seals.put(id,new Seal(person,issuer,flag,reward));db.setDirty();return id;
 }
 static Seal verify(ServerLevel l,UUID id,UUID target,String issuer){
  if(id==null||target==null||issuer.isEmpty())return null;
  var db=get(l);if(db.claimed.contains(id))return null;var v=db.seals.get(id);
  return v!=null&&v.target.equals(target)&&v.issuer.equals(issuer)&&
      CityGateInspection.Ledger.forLevel(l.getServer().overworld()).wanted(issuer,target)?v:null;
 }
 static net.minecraft.world.item.Item coin(){
  return net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.parse("realwalkers:angel_coin_1")).orElse(null);
 }
 static boolean redeem(ServerPlayer holder,UUID caseId,Walker accused,Walker receiving){
  var l=holder.serverLevel();var db=get(l);var seal=db.seals.get(caseId);
  if(seal==null||seal.reward<=0||verify(l,caseId,accused.getUUID(),seal.issuer)==null||
      !seal.issuer.equals(location(l,holder.blockPosition()))||!seal.issuer.equals(location(l,accused.blockPosition()))||
      !seal.issuer.equals(location(l,receiving.blockPosition())))return false;
  var pins=JusticePrecinct.generated(l,seal.issuer);
  if(pins!=null){
   var station=JusticePrecinct.get(l).sites.get(seal.issuer);
   if(station==null||!station.officer().equals(receiving.getUUID())||
      pins.office().distSqr(receiving.blockPosition())>9*9)return false;
  }
  var coin=coin();int free=holder.getInventory().getFreeSlot();
  if(coin==null||free<0||!dev.realwalkers.encounter.GodoneRestraints.handOverWanted(holder,accused,receiving))return false;
  if(pins!=null)CitySafety.acceptHandover(l,seal.issuer,receiving,accused);
  db.claimed.add(caseId);db.posted.values().removeIf(p->p.caseId.equals(caseId));db.setDirty();
  holder.getInventory().setItem(free,new net.minecraft.world.item.ItemStack(coin,seal.reward));holder.getInventory().setChanged();
  TownReputation.bounty(l,seal.issuer,holder,receiving);return true;
 }
 static void publish(ServerLevel l,WantedNotice n){
  var db=get(l);var v=verify(l,n.sealId(),n.target(),n.city());var area=location(l,n.blockPosition());
  if(v!=null)RoadsideWantedBoard.observe(l,n);
  if(v==null||area.isEmpty()){erase(l,n.getUUID());return;}
  var p=new Post(n.sealId(),area,n.blockPosition().immutable());
  if((db.posted.containsKey(n.getUUID())||db.posted.size()<4096)&&!p.equals(db.posted.put(n.getUUID(),p)))db.setDirty();
 }
 static void erase(ServerLevel l,UUID id){var db=get(l);if(db.posted.remove(id)!=null)db.setDirty();}
 static WantedWarrants load(CompoundTag n,HolderLookup.Provider unused){
  var db=new WantedWarrants();
  for(Tag q:n.getList("Seals",Tag.TAG_COMPOUND)){
   var t=(CompoundTag)q;if(t.hasUUID("Id")&&t.hasUUID("Target")&&t.getInt("Flag")>0)db.seals.put(t.getUUID("Id"),new Seal(t.getUUID("Target"),t.getString("Issuer"),t.getInt("Flag"),t.getInt("Reward")));
  }
  for(Tag q:n.getList("Posts",Tag.TAG_COMPOUND)){
   var t=(CompoundTag)q;if(t.hasUUID("Poster")&&t.hasUUID("Case")&&db.seals.containsKey(t.getUUID("Case")))db.posted.put(t.getUUID("Poster"),new Post(t.getUUID("Case"),t.getString("Territory"),BlockPos.of(t.getLong("Pos"))));
  }
  for(Tag q:n.getList("Claimed",Tag.TAG_STRING))try{db.claimed.add(UUID.fromString(q.getAsString()));}catch(IllegalArgumentException ignored){}
  return db;
 }
 @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider unused){
  var sealsList=new ListTag();seals.forEach((id,w)->{var t=new CompoundTag();t.putUUID("Id",id);t.putUUID("Target",w.target);t.putString("Issuer",w.issuer);t.putInt("Flag",w.flag);t.putInt("Reward",w.reward);sealsList.add(t);});n.put("Seals",sealsList);
  var postList=new ListTag();posted.forEach((id,p)->{var t=new CompoundTag();t.putUUID("Poster",id);t.putUUID("Case",p.caseId);t.putString("Territory",p.territory);t.putLong("Pos",p.position.asLong());postList.add(t);});n.put("Posts",postList);var paid=new ListTag();claimed.forEach(id->paid.add(StringTag.valueOf(id.toString())));n.put("Claimed",paid);
  return n;
 }
}
