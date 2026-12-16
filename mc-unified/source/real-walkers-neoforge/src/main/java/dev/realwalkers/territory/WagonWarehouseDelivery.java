package dev.realwalkers.territory;
import java.util.*;
import java.util.function.Predicate;
import dev.realwalkers.Walker;
import net.favouriteless.trotting_wagons.common.entities.base.AbstractInventoryWagon;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.Vec3;

/** Receipt-based transfer into a registered real warehouse barrel; no loose or fabricated items. */
public final class WagonWarehouseDelivery {
 public enum Status{DELIVERED, LOADED, UNSUPPORTED, NOT_READY, NO_STOCK, FULL, CHANGED, FAILED}
 public record Receipt(Status status,UUID wagon,BlockPos barrel,ItemStack delivered){
   public Receipt {delivered=delivered.copy();}
   @Override public ItemStack delivered(){return delivered.copy();}
 }
 private WagonWarehouseDelivery(){}
 /**
  * Call on authoritative server thread following native route arrival. The predicate must match
  * exactly the known warehouse barrel inside its claim. The caller should independently confirm
  * stopped for 10 ticks and any gate policy, before calling this instantaneous rechecked transfer.
  */
 public static Receipt deliver(ServerLevel l,Walker driver,AbstractInventoryWagon wagon,BlockPos target,
          Predicate<BlockPos> registeredWarehouse,int wagonSlot,int maxItems){
   if(!l.getServer().isSameThread()||wagon.level()!=l||driver.level()!=l||!driver.isAlive()||!wagon.isAlive()
       ||wagon.getFirstPassenger()!=driver||driver.getVehicle()!=wagon||maxItems<1||maxItems>64)
       return of(Status.UNSUPPORTED,wagon,target);
   if(l.getChunkSource().getChunkNow(target.getX()>>4,target.getZ()>>4)==null
       ||!registeredWarehouse.test(target)||!l.getWorldBorder().isWithinBounds(target)
       ||wagon.getDeltaMovement().horizontalDistanceSqr()>.0004
       ||wagon.distanceToSqr(Vec3.atCenterOf(target))>36||driver.distanceToSqr(Vec3.atCenterOf(target))>36)
       return of(Status.NOT_READY,wagon,target);
   if(!l.getBlockState(target).is(Blocks.BARREL)||!(l.getBlockEntity(target) instanceof BarrelBlockEntity store)
       ||store.getLootTable()!=null)return of(Status.NOT_READY,wagon,target);
   var inventory=wagon.getItems();
   if(wagonSlot<0||wagonSlot>=inventory.getSlots())return of(Status.UNSUPPORTED,wagon,target);
   var original=inventory.getStackInSlot(wagonSlot).copy();
   if(original.isEmpty())return of(Status.NO_STOCK,wagon,target);
   int count=Math.min(maxItems,original.getCount());
   var payload=original.copyWithCount(count);
   if(!ItemStack.matches(inventory.extractItem(wagonSlot,count,true),payload))return of(Status.CHANGED,wagon,target);
   var moves=new LinkedHashMap<Integer,ItemStack>();
   var prior=new LinkedHashMap<Integer,ItemStack>();
   int remaining=count;
   for(int pass=0;pass<2&&remaining>0;pass++)for(int i=0;i<store.getContainerSize()&&remaining>0;i++){
     var old=store.getItem(i).copy();
     if(pass==0?(old.isEmpty()||!ItemStack.isSameItemSameComponents(old,payload)):!old.isEmpty())continue;
     if(!store.canPlaceItem(i,payload))continue;
     int add=Math.min(remaining,store.getMaxStackSize(payload)-old.getCount());
     if(add<=0)continue;
     moves.put(i,payload.copyWithCount(old.getCount()+add));prior.put(i,old);remaining-=add;
   }
   if(remaining!=0)return of(Status.FULL,wagon,target); // all or nothing
   if(!ItemStack.matches(original,inventory.getStackInSlot(wagonSlot))||l.getBlockEntity(target)!=store
       ||prior.entrySet().stream().anyMatch(e->!ItemStack.matches(e.getValue(),store.getItem(e.getKey()))))
       return of(Status.CHANGED,wagon,target);
   var moved=new ArrayList<Integer>();
   try{
     var acquired=inventory.extractItem(wagonSlot,count,false);
     if(!ItemStack.matches(payload,acquired))throw new IllegalStateException("native extraction differed");
     for(var e:moves.entrySet()){
       moved.add(e.getKey());store.setItem(e.getKey(),e.getValue());
       if(!ItemStack.matches(e.getValue(),store.getItem(e.getKey())))throw new IllegalStateException("warehouse write refused");
     }
     store.setChanged();
     return new Receipt(Status.DELIVERED,wagon.getUUID(),target,payload);
   }catch(RuntimeException failed){
     for(var i:moved.reversed())store.setItem(i,prior.get(i));store.setChanged();
     inventory.setStackInSlot(wagonSlot,original);
     return of(Status.FAILED,wagon,target);
   }
 }
 /** Return stock is taken from a real matching warehouse stack; a full wagon cannot consume it. */
 public static Receipt load(ServerLevel l,Walker driver,AbstractInventoryWagon wagon,BlockPos target,
          Predicate<BlockPos> registeredWarehouse,int barrelSlot,int wagonSlot,ItemStack request){
   if(request.isEmpty()||request.getCount()>64||!l.getServer().isSameThread()||wagon.level()!=l||driver.level()!=l||
      !driver.isAlive()||!wagon.isAlive()||wagon.getFirstPassenger()!=driver||driver.getVehicle()!=wagon)
      return of(Status.UNSUPPORTED,wagon,target);
   if(l.getChunkSource().getChunkNow(target.getX()>>4,target.getZ()>>4)==null||
      !registeredWarehouse.test(target)||!l.getWorldBorder().isWithinBounds(target)||
      wagon.getDeltaMovement().horizontalDistanceSqr()>.0004||
      wagon.distanceToSqr(Vec3.atCenterOf(target))>36||driver.distanceToSqr(Vec3.atCenterOf(target))>36)
      return of(Status.NOT_READY,wagon,target);
   if(!l.getBlockState(target).is(Blocks.BARREL)||!(l.getBlockEntity(target) instanceof BarrelBlockEntity store)||
      store.getLootTable()!=null)return of(Status.NOT_READY,wagon,target);
   var inventory=wagon.getItems();
   if(barrelSlot<0||barrelSlot>=store.getContainerSize()||wagonSlot<0||wagonSlot>=inventory.getSlots())
      return of(Status.UNSUPPORTED,wagon,target);
   var stored=store.getItem(barrelSlot).copy();var from=inventory.getStackInSlot(wagonSlot).copy();
   if(stored.getCount()<request.getCount()||!ItemStack.isSameItemSameComponents(stored,request))return of(Status.NO_STOCK,wagon,target);
   if(!inventory.insertItem(wagonSlot,request.copy(),true).isEmpty())return of(Status.FULL,wagon,target);
   if(l.getBlockEntity(target)!=store||!ItemStack.matches(stored,store.getItem(barrelSlot))||
      !ItemStack.matches(from,inventory.getStackInSlot(wagonSlot)))return of(Status.CHANGED,wagon,target);
   var after=stored.copyWithCount(stored.getCount()-request.getCount());
   try{
     store.setItem(barrelSlot,after);
     if(!ItemStack.matches(after,store.getItem(barrelSlot))||!inventory.insertItem(wagonSlot,request.copy(),false).isEmpty()||
        !ItemStack.matches(request.copyWithCount(from.getCount()+request.getCount()),inventory.getStackInSlot(wagonSlot)))
          throw new IllegalStateException("native loading refused");
     store.setChanged();return new Receipt(Status.LOADED,wagon.getUUID(),target,request);
   }catch(RuntimeException ex){
     store.setItem(barrelSlot,stored);store.setChanged();inventory.setStackInSlot(wagonSlot,from);
     return of(Status.FAILED,wagon,target);
   }
 }
 private static Receipt of(Status s,AbstractInventoryWagon w,BlockPos p){return new Receipt(s,w.getUUID(),p,ItemStack.EMPTY);}
}
