package dev.realwalkers;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import dev.realwalkers.territory.TownResidentDay;

/** A named actual stack held in escrow on the courier. No phantom hand item can drop or duplicate it. */
@EventBusSubscriber(modid="realwalkers")
public final class SquadMaterialHandoff {
 private static final String CARGO="GodoneSquadCargo";
 private static boolean book(ItemStack s){return LifeSquad.BOOK.equals(BuiltInRegistries.ITEM.getKey(s.getItem()));}
 private static void say(ServerPlayer p,String text){p.sendSystemMessage(Component.literal(text));}
 @SubscribeEvent(priority=EventPriority.HIGHEST)
 public static void click(PlayerInteractEvent.EntityInteract e){
  if(e.getHand()!=InteractionHand.MAIN_HAND||!(e.getEntity() instanceof ServerPlayer p)||p.isCreative()||p.isSpectator()||
     !(e.getTarget() instanceof Walker w)||!(w.level() instanceof ServerLevel l)||!w.isAlive()||w.isSleeping()||
     p.distanceToSqr(w)>16||!p.hasLineOfSight(w))return;
  var main=p.getMainHandItem();var off=p.getOffhandItem();var info=w.getPersistentData();
  boolean pickup=book(main)&&!p.isShiftKeyDown()||book(off)&&main.isEmpty()&&p.isShiftKeyDown();
  boolean pack=book(off)&&main.getItem() instanceof BlockItem&&p.isShiftKeyDown();
  if(!pack&&!pickup)return;
  var cargo=info.getCompound(CARGO);
  if(pack){
   if(!LifeSquad.signed(l,p.getUUID(),w.getUUID()))return;
   e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
   if(!cargo.isEmpty()){say(p,"这位工匠仍有一包未交接材料。");return;}
   if(!TownResidentDay.squadInvite(w).isEmpty()){say(p,"这位工匠现在不方便接材料。");return;}
   var payload=main.copyWithCount(Math.min(main.getCount(),16));
   var next=new CompoundTag();next.putUUID("Owner",p.getUUID());next.put("Stack",payload.save(p.registryAccess()));
   info.put(CARGO,next);main.shrink(payload.getCount());p.getInventory().setChanged();w.swing(InteractionHand.MAIN_HAND,true);
   say(p,w.getName().getString()+" 接过了 "+payload.getHoverName().getString()+" ×"+payload.getCount()+"。");
  }else if(cargo.hasUUID("Owner")&&cargo.getUUID("Owner").equals(p.getUUID())){
   boolean atWork=book(main);
   if(atWork&&(!LifeSquad.signed(l,p.getUUID(),w.getUUID())||!LifeSquad.activeJob(l,p.getUUID(),w.blockPosition())||!TownResidentDay.arrivedForSquad(w)))return;
   e.setCanceled(true);e.setCancellationResult(InteractionResult.SUCCESS);
   var payload=ItemStack.parseOptional(p.registryAccess(),cargo.getCompound("Stack"));
   if(payload.isEmpty()){info.remove(CARGO);return;}
   int original=payload.getCount();p.getInventory().add(payload);int sent=original-payload.getCount();
   if(sent==0){say(p,"背包满了，材料仍在工匠这里。");return;}
   if(payload.isEmpty())info.remove(CARGO);else {cargo.put("Stack",payload.save(p.registryAccess()));info.put(CARGO,cargo);}
   p.getInventory().setChanged();w.getLookControl().setLookAt(p,30,30);w.swing(InteractionHand.MAIN_HAND,true);
   say(p,w.getName().getString()+(atWork?" 在工地交接了 ":" 退回了 ")+sent+" 个建材。");
  }
 }
 @SubscribeEvent(priority=EventPriority.LOWEST)
 public static void death(LivingDropsEvent e){
  if(!(e.getEntity() instanceof Walker w)||!(w.level() instanceof ServerLevel l)||e.isCanceled())return;
  var info=w.getPersistentData();var cargo=info.getCompound(CARGO);
  var stack=ItemStack.parseOptional(l.registryAccess(),cargo.getCompound("Stack"));
  if(!stack.isEmpty()){
   e.getDrops().add(new net.minecraft.world.entity.item.ItemEntity(l,w.getX(),w.getY(),w.getZ(),stack));
   info.remove(CARGO);
  }
 }
 private SquadMaterialHandoff(){}
}
