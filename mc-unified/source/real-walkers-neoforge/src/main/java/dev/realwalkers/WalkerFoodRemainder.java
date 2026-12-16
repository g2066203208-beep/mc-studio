package dev.realwalkers;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.UseAnim;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

/** LivingEntity.eat consumes food, but nonplayers do not get Player's food-container handling. */
@EventBusSubscriber(modid="realwalkers")
public final class WalkerFoodRemainder {
    @SubscribeEvent public static void finish(LivingEntityUseItemEvent.Finish event){
        if(!(event.getEntity() instanceof Walker walker)||!(walker.level() instanceof ServerLevel)
             ||!event.getResultStack().isEmpty()||event.getItem().isEmpty()
             ||event.getItem().getCount()!=1||event.getItem().getUseAnimation()!=UseAnim.EAT)return;
        var food=event.getItem().getFoodProperties(walker);
        if(food!=null) food.usingConvertsTo().ifPresent(leftover->event.setResultStack(leftover.copy()));
    }
    private WalkerFoodRemainder(){}
}
