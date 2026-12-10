package dev.realwalkers;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.GAME)
public final class AngelSurvivalHud {
    @SubscribeEvent public static void survival(RenderGuiLayerEvent.Pre event){
        var player=Minecraft.getInstance().player;
        if(player==null||!AngelPlayerRanks.angelForm(player))return;
        var layer=event.getName();
        if(layer.equals(VanillaGuiLayers.PLAYER_HEALTH)||layer.equals(VanillaGuiLayers.FOOD_LEVEL)
            ||layer.equals(VanillaGuiLayers.AIR_LEVEL)||layer.equals(VanillaGuiLayers.ARMOR_LEVEL))event.setCanceled(true);
    }
}
