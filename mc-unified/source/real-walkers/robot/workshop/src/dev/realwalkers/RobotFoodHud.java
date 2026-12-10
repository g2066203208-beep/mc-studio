package dev.realwalkers;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.GAME)
public final class RobotFoodHud {
    @SubscribeEvent public static void hideFood(RenderGuiLayerEvent.Pre event){
        var player=Minecraft.getInstance().player;
        if(player!=null&&RobotBody.active(player)&&event.getName().equals(VanillaGuiLayers.FOOD_LEVEL))
            event.setCanceled(true);
    }
}
