package dev.realwalkers;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/** Fictional in-world observations sourced from game hits, real items and native body transforms. */
final class ForensicTrail {
 private static final String LINK="GodoneWeaponIncident", SEAL="GodoneWeaponSeal";
 private record Track(String kind,String zone,String item,UUID token,BlockPos scene,BlockPos found,List<BlockPos> trail,boolean secured){
  Track found(BlockPos point){
   var next=new ArrayList<>(trail);if((next.isEmpty()||next.getLast().distSqr(point)>=9)&&next.size()<24)next.add(point.immutable());
   return new Track(kind,zone,item,token,scene,point.immutable(),List.copyOf(next),secured);
  }
  Track sealed(){return new Track(kind,zone,item,token,scene,found,trail,true);}
 }
 private static Data data(ServerLevel l){return l.getDataStorage().computeIfAbsent(Data.FACTORY,"godone_forensic_trail");}
 static void capture(ServerLevel l,UUID id,Walker victim,LivingEntity attacker,DamageSource source){
  var d=data(l);if(d.trails.size()>=1024||d.trails.containsKey(id))return;
  var weapon=source.getWeaponItem();String kind="未确定";String name="";UUID token=null;
  if(source.is(DamageTypeTags.IS_PROJECTILE))kind="飞射物接触痕";
  else if(weapon!=null&&weapon.is(ItemTags.SWORDS))kind="刃器接触痕";
  else if(weapon!=null&&weapon.is(ItemTags.AXES))kind="斧类接触痕";
  else if(source.getDirectEntity()==attacker)kind="近身撞击痕";
  // Bind only the item actually used and still held in the main hand. An arrow
  // impact must not label an unrelated sword the attacker switched to.
  var held=attacker.getMainHandItem();
  if(weapon!=null&&!weapon.isEmpty()&&weapon.getCount()==1&&held.getCount()==1&&
     ItemStack.isSameItemSameComponents(weapon,held)&&!source.is(DamageTypeTags.IS_PROJECTILE)){
   var old=held.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
   if(!old.hasUUID(SEAL)){
    token=UUID.randomUUID();var unique=token;
    name=BuiltInRegistries.ITEM.getKey(weapon.getItem()).toString();
    CustomData.update(DataComponents.CUSTOM_DATA,held,t->{t.putUUID(LINK,id);t.putUUID(SEAL,unique);});
    if(attacker instanceof ServerPlayer p)p.getInventory().setChanged();
   }
  }
  var zone=zone(victim,attacker,source);
  d.trails.put(id,new Track(kind,zone,name,token,victim.blockPosition().immutable(),null,List.of(),false));d.setDirty();
 }
 private static String zone(LivingEntity victim,LivingEntity attacker,DamageSource source){
  Vec3 from,to;
  if(source.is(DamageTypeTags.IS_PROJECTILE)&&source.getDirectEntity()!=null){
   var arrow=source.getDirectEntity();var motion=arrow.getDeltaMovement();
   if(motion.lengthSqr()<.001)return "部位未确定";
   from=arrow.position().subtract(motion);to=arrow.position().add(motion);
  }else{
   if(source.getDirectEntity()!=attacker)return "部位未确定";
   from=attacker.getEyePosition();to=from.add(attacker.getLookAngle().scale(4.5));
  }
  var box=victim.getBoundingBox();var hit=box.clip(from,to);
  if(hit.isEmpty())return "部位未确定";
  double y=(hit.get().y-box.minY)/Math.max(.1,box.getYsize());
  return y>=.78?"上段受击":y>=.35?"躯干部位受击":"下段受击";
 }
 static void observe(ServerLevel l,UUID id,BlockPos position){
  if(position==null)return;
  var d=data(l);var t=d.trails.get(id);
  if(t==null||Objects.equals(position,t.found))return;
  d.trails.put(id,t.found(position));d.setDirty();
 }
 static String description(ServerLevel l,UUID id){
  var t=data(l).trails.get(id);if(t==null)return "没有可靠的受击记录。";
  boolean moved=t.found!=null&&t.scene.distSqr(t.found)>9;
  return t.kind+"，"+t.zone+"。"+(moved?"发现地偏离打斗地，方向与原因仍需比对。":"尚无可确认的搬动证据。")+
    (t.secured?" 凶器已封存。":" 仅凭伤痕不能确认凶器或责任人。");
 }
 static boolean matchingWeapon(ServerLevel l,UUID id,ItemStack actual){
  var t=data(l).trails.get(id);if(t==null||t.secured||t.token==null||actual.getCount()!=1||
    !t.item.equals(BuiltInRegistries.ITEM.getKey(actual.getItem()).toString()))return false;
  var n=actual.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
  return n.hasUUID(LINK)&&id.equals(n.getUUID(LINK))&&n.hasUUID(SEAL)&&t.token.equals(n.getUUID(SEAL));
 }
 static void seal(ServerLevel l,UUID id){
  var d=data(l);var t=d.trails.get(id);if(t!=null){d.trails.put(id,t.sealed());d.setDirty();}
 }
 private static final class Data extends SavedData{
  static final Factory<Data> FACTORY=new Factory<>(Data::new,Data::load,null);
  final LinkedHashMap<UUID,Track> trails=new LinkedHashMap<>();
  static Data load(CompoundTag n,HolderLookup.Provider ignored){
   var d=new Data();for(var q:n.getList("Trace",Tag.TAG_COMPOUND)){
    var t=(CompoundTag)q;if(!t.hasUUID("Id")||d.trails.size()>=1024)continue;
    var points=Arrays.stream(t.getLongArray("Route")).limit(24).mapToObj(BlockPos::of).toList();
    d.trails.put(t.getUUID("Id"),new Track(t.getString("Kind"),t.getString("Zone"),t.getString("Item"),t.hasUUID("Token")?t.getUUID("Token"):null,
       BlockPos.of(t.getLong("Scene")),t.contains("Found")?BlockPos.of(t.getLong("Found")):null,points,t.getBoolean("Secured")));
   }return d;
  }
  @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider ignored){
   var list=new ListTag();trails.forEach((id,e)->{
    var t=new CompoundTag();t.putUUID("Id",id);t.putString("Kind",e.kind);t.putString("Zone",e.zone);t.putString("Item",e.item);t.putLong("Scene",e.scene.asLong());
    if(e.token!=null)t.putUUID("Token",e.token);if(e.found!=null)t.putLong("Found",e.found.asLong());t.putBoolean("Secured",e.secured);
    t.putLongArray("Route",e.trail.stream().mapToLong(BlockPos::asLong).toArray());list.add(t);
   });n.put("Trace",list);return n;
  }
 }
}
