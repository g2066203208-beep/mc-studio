package dev.realwalkers.territory;

import java.util.*;
import java.util.function.BooleanSupplier;
import dev.realwalkers.Walker;
import dev.realwalkers.work.WorkerInventory;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The town scheduler supplies a genuine need and a shop's walkable standing points. */
@EventBusSubscriber(modid="realwalkers")
public final class NpcPhysicalShopping{
 private static final int WALK_EVERY=16, MAX_TRAVEL=400;
 private static final Map<UUID,Visit> ACTIVE=new HashMap<>();
 private NpcPhysicalShopping(){}
 public enum Shopper { RESIDENT,VISITOR }
 public static boolean ownsMotion(Walker npc){return ACTIVE.containsKey(npc.getUUID());}
 private enum Phase { SHELF,CASHIER,RETURN }
 public static boolean schedule(Walker npc,Shopper role,ItemFrame shelf,BlockPos pickStand,BlockPos payStand,
       PhysicalShelfSale.Stall shop,int price,BooleanSupplier isOpen){
  if(!(npc.level() instanceof ServerLevel l)||!l.getServer().isSameThread()||!npc.isAlive()||npc.isPassenger()||
    !( (Object)npc instanceof WorkerInventory)||shelf.level()!=l||!shelf.isAlive()||shelf.getItem().isEmpty()||
    !npc.getMainHandItem().isEmpty()||price<1||!isOpen.getAsBoolean()||ACTIVE.containsKey(npc.getUUID())||
    ACTIVE.values().stream().anyMatch(c->c.frame.equals(shelf.getUUID()))||!shop.inside().contains(pickStand.getCenter())||
    !shop.inside().contains(payStand.getCenter())||!shop.cashier().closerThan(payStand,4)||!shelf.blockPosition().closerThan(pickStand,3))return false;
  ACTIVE.put(npc.getUUID(),new Visit(l,npc,role,shelf,pickStand,payStand,shop,price,isOpen));return true;
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
  if(e.getServer().getTickCount()%4!=0||ACTIVE.isEmpty())return;
  for(var i=ACTIVE.values().iterator();i.hasNext();){
   var j=i.next();if(j.level.getServer()==e.getServer()&&j.tick())i.remove();
  }
 }
 @SubscribeEvent public static void stop(ServerStoppingEvent e){
  for(var i=ACTIVE.values().iterator();i.hasNext();){
   var j=i.next();if(j.level.getServer()==e.getServer()){j.returnIfPresent();i.remove();}
  }
 }
 private static final class Visit{
  final ServerLevel level;final Walker npc;final Shopper role;final UUID frame;
  final BlockPos fpos,pick,pay;
  final PhysicalShelfSale.Stall shop;final int price;final BooleanSupplier open;
  Phase phase=Phase.SHELF;int ticks;ItemStack held=ItemStack.EMPTY;
  Visit(ServerLevel l,Walker npc,Shopper role,ItemFrame shelf,BlockPos pick,BlockPos pay,PhysicalShelfSale.Stall shop,int price,BooleanSupplier open){
    this.level=l;this.npc=npc;this.role=role;frame=shelf.getUUID();fpos=shelf.blockPosition();
    this.pick=pick;this.pay=pay;this.shop=shop;this.price=price;this.open=open;
  }
  ItemFrame shelf(){return level.hasChunkAt(fpos)&&level.getEntity(frame) instanceof ItemFrame f&&f.isAlive()?f:null;}
  boolean tick(){
    if(npc.isRemoved()||!npc.isAlive()||npc.level()!=level)return true;
    ticks+=4;
    if(phase==Phase.SHELF&&(!open.getAsBoolean()||ticks>MAX_TRAVEL||!npc.getMainHandItem().isEmpty()))return finish();
    if(phase==Phase.CASHIER&&(!open.getAsBoolean()||ticks>MAX_TRAVEL)){phase=Phase.RETURN;ticks=0;}
    if(phase==Phase.RETURN&&ticks>MAX_TRAVEL)return finish();
    if(phase!=Phase.SHELF&&(held.isEmpty()||!ItemStack.matches(npc.getMainHandItem(),held)))return finish();
    var target=phase==Phase.CASHIER?pay:pick;
    if(!target.closerToCenterThan(npc.position(),1.8)){
      if(ticks%WALK_EVERY==4)npc.getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,0.9);
      return false;
    }
    npc.getNavigation().stop();
    if(phase==Phase.SHELF){
      var f=shelf();
      if(f==null||f.getItem().isEmpty())return finish();
      if(npc.getEyePosition().distanceToSqr(f.position())>9){if(ticks%WALK_EVERY==4)npc.getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,0.9);return false;}
      npc.getLookControl().setLookAt(f,40,30);
      npc.swing(InteractionHand.MAIN_HAND);
      var item=f.getItem().copyWithCount(1);
      f.setItem(ItemStack.EMPTY);
      npc.setItemInHand(InteractionHand.MAIN_HAND,item);
      held=item.copy();phase=Phase.CASHIER;ticks=0;return false;
    }
    if(phase==Phase.RETURN){returnIfPresent();return finish();}
    if(!shop.cashier().closerToCenterThan(npc.position(),4)||!level.hasChunkAt(shop.cashier())||
        !(level.getBlockEntity(shop.cashier()) instanceof BarrelBlockEntity till)){
      phase=Phase.RETURN;ticks=0;return false;
    }
    var bag=((WorkerInventory)(Object)npc).realwalkersWorkInventory();
    if(GodoneMarketCheckout.settleCarriedGood(till,bag,held,price)==GodoneMarketCheckout.Result.PAID){
      npc.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
      com.mojang.logging.LogUtils.getLogger().info("GODONE_NPC_SHOP_PAID shopper={} city={} item={} price={}",role,shop.city(),held.getItem(),price);
      dev.realwalkers.TownReputation.trade(level,shop.city(),npc,shop.cashier());
      npc.getPersistentData().putLong("GodoneLastShoppingDay",Math.floorDiv(level.getDayTime(),24000L)+1);
      held=ItemStack.EMPTY;return finish();
    }
    phase=Phase.RETURN;ticks=0;return false;
  }
  void returnIfPresent(){
    var f=shelf();
    if(f!=null&&f.getItem().isEmpty()&&!held.isEmpty()&&ItemStack.matches(npc.getMainHandItem(),held)){
      f.setItem(npc.getMainHandItem().copyWithCount(1));npc.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);held=ItemStack.EMPTY;
    }
  }
  boolean finish(){npc.getNavigation().stop();return true;}
 }
}
