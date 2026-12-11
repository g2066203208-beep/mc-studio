package dev.realwalkers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent.Pre;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(
   modid = "realwalkers",
   value = {Dist.CLIENT},
   bus = Bus.GAME
)
public final class AngelSurvivalHud {
   @SubscribeEvent
   public static void survival(Pre var0) {
      LocalPlayer var1 = Minecraft.getInstance().player;
      if (var1 != null && AngelPlayerRanks.angelForm(var1)) {
         ResourceLocation var2 = var0.getName();
         if (var2.equals(VanillaGuiLayers.PLAYER_HEALTH)
            || var2.equals(VanillaGuiLayers.FOOD_LEVEL)
            || var2.equals(VanillaGuiLayers.AIR_LEVEL)
            || var2.equals(VanillaGuiLayers.ARMOR_LEVEL)) {
            var0.setCanceled(true);
         }
      }
   }
}
