package dev.realwalkers.territory;

import java.util.*;
import dev.realwalkers.Walker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Stock is removed from a local barrel and only becomes visible when the clerk reaches the shelf. */
@EventBusSubscriber(modid="realwalkers")
public final class NpcShelfRestock {
 private static final Map<UUID,Job> ACTIVE=new HashMap<>();
 private NpcShelfRestock(){}
 public record Assignment(BlockPos stock,BlockPos stockStand,BlockPos shelfStand,Item product){}
 public static boolean ownsMotion(Walker w){return ACTIVE.containsKey(w.getUUID());}
 public static boolean schedule(Walker w,ItemFrame f,Assignment a,PhysicalShelfSale.Stall shop){
  if(!(w.level() instanceof ServerLevel l)||!l.getServer().isSameThread()||!w.isAlive()||w.isPassenger()||
      w.getTarget()!=null||f.level()!=l||!f.isAlive()||!f.getItem().isEmpty()||!w.getMainHandItem().isEmpty()||
      a.stock().equals(shop.cashier())||!shop.inside().contains(a.stock().getCenter())||
      !shop.inside().contains(a.stockStand().getCenter())||!shop.inside().contains(a.shelfStand().getCenter())||
      !a.stockStand().closerThan(a.stock(),3)||!a.shelfStand().closerThan(f.blockPosition(),3)||
      ACTIVE.containsKey(w.getUUID())||NpcPhysicalShopping.ownsMotion(w)||
      ACTIVE.values().stream().anyMatch(j->j.frame.equals(f.getUUID())))return false;
  var stock=l.getBlockEntity(a.stock());
  if(!(stock instanceof BarrelBlockEntity b)||b.countItem(a.product())==0)return false;
  ACTIVE.put(w.getUUID(),new Job(l,w,f,a));return true;
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){
  if(e.getServer().getTickCount()%4!=0||ACTIVE.isEmpty())return;
  for(var x=ACTIVE.values().iterator();x.hasNext();){
   var j=x.next();if(j.l.getServer()==e.getServer()&&j.step())x.remove();
  }
 }
 @SubscribeEvent public static void stop(ServerStoppingEvent e){
  ACTIVE.values().removeIf(j->{if(j.l.getServer()!=e.getServer())return false;j.returnHeld();return true;});
 }
 private static final class Job{
   final ServerLevel l;final Walker clerk;final UUID frame;final BlockPos shelfPos;final Assignment plan;
   ItemStack carried=ItemStack.EMPTY;int ticks;boolean returning;
   Job(ServerLevel l,Walker clerk,ItemFrame shelf,Assignment a){this.l=l;this.clerk=clerk;frame=shelf.getUUID();shelfPos=shelf.blockPosition();plan=a;}
   BarrelBlockEntity barrel(){return l.hasChunkAt(plan.stock())&&l.getBlockEntity(plan.stock()) instanceof BarrelBlockEntity b?b:null;}
   ItemFrame shelf(){return l.hasChunkAt(shelfPos)&&l.getEntity(frame) instanceof ItemFrame f&&f.isAlive()?f:null;}
   boolean step(){
    if(clerk.isRemoved()||!clerk.isAlive()||clerk.level()!=l)return true;
    ticks+=4;
    if(ticks>400){if(carried.isEmpty()||returning)return finish();returning=true;ticks=0;}
    var f=shelf();
    if(f==null||!f.getItem().isEmpty()){if(carried.isEmpty())return finish();returning=true;}
    if(!carried.isEmpty()&&!ItemStack.matches(clerk.getMainHandItem(),carried))return finish();
    var target=carried.isEmpty()||returning?plan.stockStand():plan.shelfStand();
    boolean stockSide=carried.isEmpty()||returning;
    boolean canReach=stockSide?plan.stock().closerToCenterThan(clerk.getEyePosition(),3):
       f!=null&&clerk.getEyePosition().distanceToSqr(f.position())<=9;
    if(!target.closerToCenterThan(clerk.position(),1.8)||!canReach){
      if(ticks%16==4)clerk.getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,.85);
      return false;
    }
    clerk.getNavigation().stop();
    if(returning){returnHeld();return finish();}
    if(carried.isEmpty()){
      if(!clerk.getMainHandItem().isEmpty())return finish();
      var b=barrel();if(b==null||!plan.stock().closerToCenterThan(clerk.getEyePosition(),3))return finish();
      for(int i=0;i<b.getContainerSize();i++)if(b.getItem(i).is(plan.product())){
        carried=b.removeItem(i,1);
        if(carried.isEmpty())return finish();
        clerk.setItemInHand(InteractionHand.MAIN_HAND,carried);clerk.swing(InteractionHand.MAIN_HAND);b.setChanged();
        com.mojang.logging.LogUtils.getLogger().info("GODONE_NPC_STOCK_TAKEN realBarrel={} product={}",plan.stock(),plan.product());
        ticks=0;return false;
      }
      return finish();
    }
    if(f==null||!f.getItem().isEmpty())return false;
    if(clerk.getEyePosition().distanceToSqr(f.position())>9){
     if(ticks%16==4)clerk.getNavigation().moveTo(target.getX()+.5,target.getY(),target.getZ()+.5,.85);
     return false;
    }
    clerk.getLookControl().setLookAt(f,35,30);
    f.setItem(carried);clerk.swing(InteractionHand.MAIN_HAND);
    clerk.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);carried=ItemStack.EMPTY;
    com.mojang.logging.LogUtils.getLogger().info("GODONE_NPC_SHELF_RESTOCK realBarrel={} shelf={} product={}",plan.stock(),shelfPos,plan.product());
    return finish();
   }
   void returnHeld(){
    var b=barrel();if(b==null||carried.isEmpty()||!ItemStack.matches(clerk.getMainHandItem(),carried))return;
    if(!plan.stock().closerToCenterThan(clerk.getEyePosition(),3))return; // Never teleport returned goods.
    for(int i=0;i<b.getContainerSize();i++){
      var old=b.getItem(i);
      if(!old.isEmpty()&&(!ItemStack.isSameItemSameComponents(old,carried)||old.getCount()>=old.getMaxStackSize()))continue;
      b.setItem(i,carried.copyWithCount(old.getCount()+1));b.setChanged();
      clerk.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);carried=ItemStack.EMPTY;return;
    }
   }
   boolean finish(){clerk.getNavigation().stop();return true;}
 }
}
