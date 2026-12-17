package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

/** No catalogue menu: the object actually leaves the registered frame and enters the shopper's hand. */
public final class PhysicalShelfSale {
 private static final String LABEL="GodoneUnpaidShelf";
 private static final String KEY="godone_unpaid_shelves";
 private PhysicalShelfSale(){}
 public enum Result { TAKEN, RETURNED, PAID, OUTSIDE, HAND_NOT_EMPTY, EMPTY_SHELF, NO_UNPAID_ITEM, PAY_FIRST, NO_PAYMENT }
 public record Stall(String city,String shop,AABB inside,BlockPos cashier){
  public Stall {Objects.requireNonNull(city);Objects.requireNonNull(shop);Objects.requireNonNull(inside);Objects.requireNonNull(cashier);}
 }
 public record Due(UUID token,String city,String shop,AABB inside,BlockPos cashier,int cost){}
 @FunctionalInterface public interface Till {boolean debit(ServerPlayer player,int price);}
 @FunctionalInterface public interface Wanted {void report(ServerLevel l,String city,UUID player);}
 public static Optional<Due> due(ServerPlayer p){
  var l=p.server.overworld();
  return l.getServer().isSameThread()?Optional.ofNullable(data(l).pending.get(p.getUUID())):Optional.empty();
 }
 public static Result take(ServerPlayer p,ItemFrame frame,Stall stall,int price){
  var l=p.serverLevel();
  if(!l.getServer().isSameThread()||l!=p.server.overworld()||frame.level()!=l||p.isSpectator()||!p.isAlive()||
    price<1||!stall.inside().contains(p.position())||!stall.inside().contains(frame.position())||p.distanceToSqr(frame)>25)return Result.OUTSIDE;
  return takeFromShelf(p,frame.position(),stall,price,frame.getItem(),()->frame.setItem(ItemStack.EMPTY));
 }
 public static Result takeFromShelf(ServerPlayer p,net.minecraft.world.phys.Vec3 source,Stall stall,int price,ItemStack supply,Runnable removeOne){
  var l=p.serverLevel();
  if(!l.getServer().isSameThread()||l!=p.server.overworld()||p.isSpectator()||!p.isAlive()||price<1||
    !stall.inside().contains(p.position())||!stall.inside().contains(source)||p.distanceToSqr(source)>25)return Result.OUTSIDE;
  var ledger=data(l);var old=ledger.pending.get(p.getUUID());
  if(old!=null)return Result.PAY_FIRST;
  if(!p.getMainHandItem().isEmpty())return Result.HAND_NOT_EMPTY;
  if(supply.isEmpty())return Result.EMPTY_SHELF;
  var token=UUID.randomUUID();
  var out=supply.copyWithCount(1);
  CustomData.update(DataComponents.CUSTOM_DATA,out,t->t.putUUID(LABEL,token));
  removeOne.run();
  p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,out);
  ledger.pending.put(p.getUUID(),new Due(token,stall.city(),stall.shop(),stall.inside(),stall.cashier(),price));
  ledger.setDirty();
  return Result.TAKEN;
 }
 public static Result pay(ServerPlayer p,Stall stall,Till till){
  var l=p.serverLevel();if(!l.getServer().isSameThread()||l!=p.server.overworld()||p.isSpectator()||!p.isAlive())return Result.OUTSIDE;
  var ledger=data(l);var due=ledger.pending.get(p.getUUID());
  if(due==null||!due.city().equals(stall.city())||!due.shop().equals(stall.shop())||!due.cashier().equals(stall.cashier()))return Result.NO_UNPAID_ITEM;
  if(!due.inside().contains(p.position())||!due.cashier().closerToCenterThan(p.position(),4))return Result.OUTSIDE;
  var onHand=p.getMainHandItem();
  if(!tagged(onHand,due.token()))return Result.NO_UNPAID_ITEM;
  if(!till.debit(p,due.cost()))return Result.NO_PAYMENT;
  CustomData.update(DataComponents.CUSTOM_DATA,onHand,t->t.remove(LABEL));
  p.getInventory().setChanged();ledger.pending.remove(p.getUUID());ledger.reported.remove(due.token());ledger.setDirty();
  dev.realwalkers.TownReputation.trade(l,due.city(),p,due.cashier());return Result.PAID;
 }
 public static boolean hasDueAt(ServerLevel l,BlockPos pos){
  return l.getServer().isSameThread()&&data(l).pending.values().stream().anyMatch(d->d.cashier().equals(pos));
 }
 public static Result returnFromShelf(ServerPlayer p,net.minecraft.world.phys.Vec3 source,Stall stall,java.util.function.Predicate<ItemStack> store){
  var l=p.serverLevel();
  if(!l.getServer().isSameThread()||l!=p.server.overworld()||p.isSpectator()||!p.isAlive()||
    !stall.inside().contains(p.position())||!stall.inside().contains(source)||p.distanceToSqr(source)>25)return Result.OUTSIDE;
  var ledger=data(l);var due=ledger.pending.get(p.getUUID());var in=p.getMainHandItem();
  if(due==null||!due.shop().equals(stall.shop())||!due.cashier().equals(stall.cashier())||!tagged(in,due.token()))return Result.NO_UNPAID_ITEM;
  var clean=in.copyWithCount(1);CustomData.update(DataComponents.CUSTOM_DATA,clean,t->t.remove(LABEL));
  if(!store.test(clean))return Result.EMPTY_SHELF;
  p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,ItemStack.EMPTY);
  ledger.pending.remove(p.getUUID());ledger.reported.remove(due.token());ledger.setDirty();
  return Result.RETURNED;
 }
 public static boolean checkExit(ServerPlayer p,Wanted wanted){
  var l=p.server.overworld();
  if(!l.getServer().isSameThread())return false;
  var ledger=data(l);var due=ledger.pending.get(p.getUUID());
  if(due==null||(p.serverLevel()==l&&due.inside().contains(p.position()))||ledger.reported.contains(due.token()))return false;
  wanted.report(l,due.city(),p.getUUID());
  ledger.reported.add(due.token());
  dev.realwalkers.TownReputation.theft(l,due.city(),p,due.cashier());
  dev.realwalkers.CitySafety.unpaid(l,due.city(),p,due.cashier(),due.token());
  ledger.setDirty();return true;
 }
 private static boolean tagged(ItemStack i,UUID token){
  if(i.isEmpty())return false;
  var t=i.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
  return t.hasUUID(LABEL)&&t.getUUID(LABEL).equals(token);
 }
 private static Data data(ServerLevel l){return l.getDataStorage().computeIfAbsent(Data.FACTORY,KEY);}
 static final class Data extends SavedData {
  static final Factory<Data> FACTORY=new Factory<>(Data::new,Data::read,null);
  final Map<UUID,Due> pending=new HashMap<>();
  final Set<UUID> reported=new HashSet<>();
  static Data read(CompoundTag tag,HolderLookup.Provider provider){
   var d=new Data();
   for(Tag t:tag.getList("Due",Tag.TAG_COMPOUND)){
    var n=(CompoundTag)t;if(!n.hasUUID("Player")||!n.hasUUID("Token")||n.getInt("Cost")<1)continue;
    var box=new AABB(n.getDouble("MinX"),n.getDouble("MinY"),n.getDouble("MinZ"),n.getDouble("MaxX"),n.getDouble("MaxY"),n.getDouble("MaxZ"));
    var token=n.getUUID("Token");
    d.pending.put(n.getUUID("Player"),new Due(token,n.getString("City"),n.getString("Shop"),box,BlockPos.of(n.getLong("Counter")),n.getInt("Cost")));
    if(n.getBoolean("Reported"))d.reported.add(token);
   }
   return d;
  }
  @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider){
   var all=new ListTag();
   for(var e:pending.entrySet()){
    var d=e.getValue();var n=new CompoundTag();n.putUUID("Player",e.getKey());n.putUUID("Token",d.token());
    n.putString("City",d.city());n.putString("Shop",d.shop());n.putInt("Cost",d.cost());n.putLong("Counter",d.cashier().asLong());
    var b=d.inside();n.putDouble("MinX",b.minX);n.putDouble("MinY",b.minY);n.putDouble("MinZ",b.minZ);
    n.putDouble("MaxX",b.maxX);n.putDouble("MaxY",b.maxY);n.putDouble("MaxZ",b.maxZ);
    n.putBoolean("Reported",reported.contains(d.token()));all.add(n);
   }
   tag.put("Due",all);return tag;
  }
 }
}
