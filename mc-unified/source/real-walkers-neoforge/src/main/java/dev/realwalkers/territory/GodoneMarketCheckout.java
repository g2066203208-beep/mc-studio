package dev.realwalkers.territory;

import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;

/** Server-owned checkout against two real containers; offer lists never represent available stock. */
public final class GodoneMarketCheckout {
 private static final ResourceLocation COIN=ResourceLocation.fromNamespaceAndPath("realwalkers","angel_coin_1");
 private GodoneMarketCheckout(){}
 public enum Result { PAID, CLOSED, INVALID_OFFER, CHANGED, OUT_OF_STOCK, INSUFFICIENT_COINS, BUYER_FULL, TILL_FULL }
 public record Quote(int slot,ItemStack expected,int amount,int unitPrice){
  public Quote{
   expected=Objects.requireNonNull(expected).copy();
   if(slot<0||amount<1||unitPrice<1||expected.isEmpty()||amount>expected.getMaxStackSize()||unitPrice>Integer.MAX_VALUE/amount)
     throw new IllegalArgumentException("invalid quote");
  }
  @Override public ItemStack expected(){return expected.copy();}
 }
 public static Result purchase(ServerPlayer buyer,BlockPos shelf,BlockPos stock,BlockPos till,Quote quote,BooleanSupplier open){
  ServerLevel l=buyer.serverLevel();
  if(!l.getServer().isSameThread()||!buyer.isAlive()||buyer.isSpectator()||
    !shelf.closerToCenterThan(buyer.position(),5)||stock.equals(till)||
    !stock.closerThan(shelf,24)||!till.closerThan(shelf,24)||
    !l.hasChunkAt(shelf)||!l.hasChunkAt(stock)||!l.hasChunkAt(till)||!open.getAsBoolean())return Result.CLOSED;
  if(!(l.getBlockEntity(stock) instanceof BarrelBlockEntity goods)||
     !(l.getBlockEntity(till) instanceof BarrelBlockEntity cashier))return Result.CLOSED;
  var coin=BuiltInRegistries.ITEM.getOptional(COIN);
  if(coin.isEmpty())return Result.CLOSED;
  var inventory=buyer.getInventory();
  var result=transact(goods,cashier,inventory,inventory.items.size(),quote,new ItemStack(coin.get()));
  if(result==Result.PAID)buyer.containerMenu.broadcastChanges();
  return result;
 }
 public static boolean cashOnly(ServerPlayer p,BlockPos counter,int price){
  var l=p.serverLevel();
  if(price<1||!l.getServer().isSameThread()||!counter.closerToCenterThan(p.position(),4)||!l.hasChunkAt(counter)||
     !(l.getBlockEntity(counter) instanceof BarrelBlockEntity till))return false;
  var coin=BuiltInRegistries.ITEM.getOptional(COIN);
  if(coin.isEmpty())return false;
  var type=new ItemStack(coin.get());var bag=p.getInventory();
  var before=snapshot(bag,bag.items.size());var oldTill=snapshot(till,till.getContainerSize());
  var after=copy(before);var newTill=copy(oldTill);
  if(!withdraw(after,type,price)||!store(till,newTill,type,price))return false;
  if(!still(bag,before)||!still(till,oldTill))return false;
  write(bag,before,after);write(till,oldTill,newTill);bag.setChanged();till.setChanged();
  return true;
 }
 static Result settleCarriedGood(Container till,Container shopper,ItemStack carried,int price){
  var coin=BuiltInRegistries.ITEM.getOptional(COIN);
  if(coin.isEmpty()||price<1||till==shopper||carried.isEmpty()||carried.getCount()!=1)return Result.INVALID_OFFER;
  var type=new ItemStack(coin.get());var original=snapshot(shopper,shopper.getContainerSize());var origTill=snapshot(till,till.getContainerSize());
  var bag=copy(original);var cash=copy(origTill);
  if(!withdraw(bag,type,price))return Result.INSUFFICIENT_COINS;
  if(!store(shopper,bag,carried,1))return Result.BUYER_FULL;
  if(!store(till,cash,type,price))return Result.TILL_FULL;
  if(!still(shopper,original)||!still(till,origTill))return Result.CHANGED;
  write(shopper,original,bag);write(till,origTill,cash);shopper.setChanged();till.setChanged();return Result.PAID;
 }
 static Result transact(Container goods,Container till,Container buyer,int bagSlots,Quote q,ItemStack currency){
  if(goods==till||till==buyer||goods==buyer||bagSlots<1||bagSlots>buyer.getContainerSize()||
    q.slot()>=goods.getContainerSize()||currency.isEmpty()||q.expected().is(currency.getItem()))return Result.INVALID_OFFER;
  // A price is bound to the original item's type and components, not merely its registry ID.
  var listed=goods.getItem(q.slot());
  if(listed.isEmpty())return Result.OUT_OF_STOCK;
  if(!ItemStack.isSameItemSameComponents(listed,q.expected()))return Result.CHANGED;
  if(listed.getCount()<q.amount())return Result.OUT_OF_STOCK;
  var bag=snapshot(buyer,bagSlots);var cash=snapshot(till,till.getContainerSize());
  var updatedBag=copy(bag);var updatedCash=copy(cash);
  int price=q.unitPrice()*q.amount();
  if(!withdraw(updatedBag,currency,price))return Result.INSUFFICIENT_COINS;
  var purchase=listed.copyWithCount(q.amount());
  if(!store(buyer,updatedBag,purchase,q.amount()))return Result.BUYER_FULL;
  if(!store(till,updatedCash,currency,price))return Result.TILL_FULL;
  if(!still(buyer,bag)||!still(till,cash)||!ItemStack.matches(listed,goods.getItem(q.slot())))return Result.CHANGED;
  // Vanilla inventories are mutated together on the single server thread, after all refusal checks.
  goods.setItem(q.slot(),listed.getCount()==q.amount()?ItemStack.EMPTY:listed.copyWithCount(listed.getCount()-q.amount()));
  write(buyer,bag,updatedBag);write(till,cash,updatedCash);
  goods.setChanged();buyer.setChanged();till.setChanged();
  return Result.PAID;
 }
 private static List<ItemStack> snapshot(Container from,int size){
   var out=new ArrayList<ItemStack>(size);for(int i=0;i<size;i++)out.add(from.getItem(i).copy());return out;
 }
 private static List<ItemStack> copy(List<ItemStack> src){return new ArrayList<>(src.stream().map(ItemStack::copy).toList());}
 private static boolean withdraw(List<ItemStack> slots,ItemStack type,int wanted){
   for(int i=0;i<slots.size()&&wanted>0;i++){
    var s=slots.get(i);if(!ItemStack.isSameItemSameComponents(s,type))continue;
    int n=Math.min(s.getCount(),wanted);wanted-=n;
    slots.set(i,n==s.getCount()?ItemStack.EMPTY:s.copyWithCount(s.getCount()-n));
   }
   return wanted==0;
 }
 private static boolean store(Container target,List<ItemStack> slots,ItemStack type,int wanted){
   for(int pass=0;pass<2&&wanted>0;pass++)for(int i=0;i<slots.size()&&wanted>0;i++){
    var s=slots.get(i);
    if((pass==0&&!ItemStack.isSameItemSameComponents(s,type))||(pass==1&&!s.isEmpty())||!target.canPlaceItem(i,type))continue;
    int n=Math.min(wanted,Math.max(0,Math.min(target.getMaxStackSize(),type.getMaxStackSize())-s.getCount()));
    if(n==0)continue;
    slots.set(i,type.copyWithCount(s.getCount()+n));wanted-=n;
   }
   return wanted==0;
 }
 private static boolean still(Container box,List<ItemStack> old){
   for(int i=0;i<old.size();i++)if(!ItemStack.matches(old.get(i),box.getItem(i)))return false;return true;
 }
 private static void write(Container box,List<ItemStack> before,List<ItemStack> slots){
   for(int i=0;i<slots.size();i++)if(!ItemStack.matches(before.get(i),slots.get(i)))box.setItem(i,slots.get(i));
 }
}
