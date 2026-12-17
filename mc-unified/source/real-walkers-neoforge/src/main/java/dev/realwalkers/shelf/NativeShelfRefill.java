package dev.realwalkers.shelf;

import java.util.*;
import dev.realwalkers.Walker;
import dev.realwalkers.GodoneShelfInteractions;
import dev.realwalkers.territory.NpcShelfRestock;
import dev.realwalkers.territory.NpcPhysicalShopping;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Bound clerk walks to the physical barrel and then to the configured face. */
public final class NativeShelfRefill {
 private static final Map<UUID,Job> ACTIVE=new HashMap<>();
 private record Job(MarketShelf.Shelf shelf,int slot,int price,BlockPos source,BlockPos drop,ItemStack offer, long deadline){}
 public static boolean ownsMotion(Walker actor){return ACTIVE.containsKey(actor.getUUID());}
 public static void tick(Level level,BlockPos p,BlockState state,MarketShelf.Shelf h){
  if(!(level instanceof ServerLevel l)||h.clerk==null||h.supply==null||!l.hasChunkAt(h.supply)||l.getGameTime()%10!=0)return;
  var stall=GodoneShelfInteractions.stallAt(l,p);
  if(stall==null||h.supply.equals(stall.cashier())||!stall.inside().contains(h.supply.getCenter()))return;
  if(!(l.getEntity(h.clerk) instanceof Walker w)||!w.isAlive()||w.isPassenger()||w.getTarget()!=null){
   var j=ACTIVE.get(h.clerk);if(j!=null&&j.shelf()==h)ACTIVE.remove(h.clerk);return;
  }
  if(!(l.getBlockEntity(h.supply) instanceof BarrelBlockEntity barrel))return;
  var j=ACTIVE.get(h.clerk);
  if(j!=null && (j.shelf().isRemoved()||l.getGameTime()>j.deadline())){
   if(j.shelf()==h)w.getNavigation().stop();ACTIVE.remove(h.clerk);j=null;
  }
  String parcel="GodoneNativeShelfRefill";
  if(j==null){
   var mark=w.getPersistentData();
   if(mark.contains(parcel)&&mark.getLong(parcel)!=p.asLong())return;
   if(!mark.contains(parcel)&&(!w.getMainHandItem().isEmpty()||NpcShelfRestock.ownsMotion(w)||NpcPhysicalShopping.ownsMotion(w)))return;
   if(mark.contains(parcel)&&w.getMainHandItem().isEmpty()){mark.remove(parcel);return;}
   for(int i=0;i<MarketShelf.SLOTS;i++){
    if(h.offer[i].isEmpty()||!h.stock[i].isEmpty())continue;
    if(mark.contains(parcel)&&!ItemStack.isSameItemSameComponents(h.offer[i],w.getMainHandItem()))continue;
    if(!mark.contains(parcel)&&slot(barrel,h.offer[i])<0)continue;
    var f=state.getValue(MarketShelf.FACING);var drop=p.relative(i<6?f:f.getOpposite());
    if(!walkable(l,drop)||!stall.inside().contains(drop.getCenter()))continue;
    BlockPos source=null;
    for(var d:Direction.Plane.HORIZONTAL){
     var q=h.supply.relative(d);if(walkable(l,q)&&stall.inside().contains(q.getCenter())){source=q;break;}
    }
    if(source==null)continue;
    j=new Job(h,i,h.price[i],source,drop,h.offer[i].copy(),l.getGameTime()+600);
    ACTIVE.put(h.clerk,j);break;
   }
   if(j==null)return;
  }
  if(j.shelf()!=h)return;
  if(h.price[j.slot()]!=j.price() || !ItemStack.isSameItemSameComponents(j.offer(),h.offer[j.slot()]) || !h.stock[j.slot()].isEmpty()){ACTIVE.remove(h.clerk);w.getNavigation().stop();return;}
  var mark=w.getPersistentData();
  boolean has=mark.contains(parcel)&&mark.getLong(parcel)==p.asLong()&&ItemStack.isSameItemSameComponents(w.getMainHandItem(),j.offer());
  var goal=has?j.drop():j.source();
  if(!goal.closerToCenterThan(w.position(),1.4)){
   if(w.getNavigation().isDone())w.getNavigation().moveTo(goal.getX()+.5,goal.getY(),goal.getZ()+.5,.88);
   return;
  }
  w.getNavigation().stop();
  if(has){
   if(h.insertFrom(j.slot(),w.getMainHandItem())){w.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);mark.remove(parcel);w.swing(InteractionHand.MAIN_HAND);ACTIVE.remove(h.clerk);}
  }else if(w.getMainHandItem().isEmpty()){
   int i=slot(barrel,j.offer());if(i<0){ACTIVE.remove(h.clerk);return;}
   ItemStack one=barrel.removeItem(i,1);if(one.isEmpty())return;
   w.setItemInHand(InteractionHand.MAIN_HAND,one);mark.putLong(parcel,p.asLong());barrel.setChanged();w.swing(InteractionHand.MAIN_HAND);
  }
 }
 private static int slot(BarrelBlockEntity b,ItemStack target){for(int i=0;i<b.getContainerSize();i++)if(!b.getItem(i).isEmpty()&&ItemStack.isSameItemSameComponents(b.getItem(i),target))return i;return -1;}
 private static boolean walkable(ServerLevel l,BlockPos p){return l.hasChunkAt(p)&&l.isEmptyBlock(p)&&l.isEmptyBlock(p.above())&&l.getBlockState(p.below()).isFaceSturdy(l,p.below(),Direction.UP);}
}
