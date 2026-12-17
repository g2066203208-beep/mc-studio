package dev.realwalkers;

import java.util.UUID;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import dev.realwalkers.encounter.GodoneRestraints;

@EventBusSubscriber(modid="realwalkers")
public final class WantedBountyCommands{
 private static CompoundTag data(ItemStack i){return i.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();}
 private static void tell(ServerPlayer p,String s){p.displayClientMessage(Component.literal(s),true);}
 @SubscribeEvent public static void register(RegisterCommandsEvent e){
  e.getDispatcher().register(Commands.literal("godone_wanted_post_bounty").requires(s->s.hasPermission(2))
   .then(Commands.argument("issuer",StringArgumentType.word())
    .then(Commands.argument("coins",IntegerArgumentType.integer(1,64)).executes(c->{
     var p=c.getSource().getPlayerOrException();var draft=p.getMainHandItem();var d=data(draft);
     if(!draft.is(WantedNotice.NOTICE)||!d.hasUUID("SourcePhoto"))return 0;
     var source=WantedPhotoEvidence.db(p.serverLevel()).entries.get(d.getUUID("SourcePhoto"));
     if(!WantedPhotoEvidence.validPortrait(source))return 0;
     var city=StringArgumentType.getString(c,"issuer");var amount=IntegerArgumentType.getInteger(c,"coins");
     var seal=WantedWarrants.signId(p,city,source.getUUID("Target"),amount);
     if(seal==null){tell(p,"签发条件、有效通缉记录、或天使币余额不满足。");return 0;}
     var out=source.copy();out.putUUID("SourcePhoto",d.getUUID("SourcePhoto"));out.putString("City",city);out.putUUID("Seal",seal);
     out.putInt("Flag",WantedWarrants.banner(p.serverLevel(),city));out.putInt("Reward",amount);out.putBoolean("Active",true);
     draft.set(DataComponents.CUSTOM_DATA,CustomData.of(out));return 1;
    }))));
  e.getDispatcher().register(Commands.literal("godone_wanted_bind")
   .then(Commands.argument("target",EntityArgument.entity()).executes(c->{
    var p=c.getSource().getPlayerOrException();var d=data(p.getOffhandItem());
    if(!p.getOffhandItem().is(WantedNotice.NOTICE)||!d.hasUUID("Seal")
       ||!(EntityArgument.getEntity(c,"target") instanceof Walker accused))return 0;
    var l=p.serverLevel();var w=WantedWarrants.verify(l,d.getUUID("Seal"),accused.getUUID(),d.getString("City"));
    if(w==null||!p.getMainHandItem().is(GodoneRestraints.ITEM.get())||WantedWarrants.location(l,p.blockPosition()).isEmpty()||
        !WantedWarrants.location(l,p.blockPosition()).equals(WantedWarrants.location(l,accused.blockPosition())))return 0;
    return GodoneRestraints.authorize(p,accused,40)&&GodoneRestraints.arrest(p,accused)?1:0;
   })));
  e.getDispatcher().register(Commands.literal("godone_wanted_handover")
   .then(Commands.argument("accused",EntityArgument.entity()).then(Commands.argument("officer",EntityArgument.entity()).executes(c->{
    var p=c.getSource().getPlayerOrException();var item=p.getMainHandItem();var d=data(item);
    if(!item.is(WantedNotice.NOTICE)||!d.hasUUID("Seal")||
       !(EntityArgument.getEntity(c,"accused") instanceof Walker a)||
       !(EntityArgument.getEntity(c,"officer") instanceof Walker receiver))return 0;
    if(!WantedWarrants.redeem(p,d.getUUID("Seal"),a,receiver)){tell(p,"须到签发国，将你实际拘束的目标交给本国卫兵，并留一格背包。");return 0;}
    tell(p,"已向签发国交人，赏金已入包。");return 1;
   }))));
 }
}
