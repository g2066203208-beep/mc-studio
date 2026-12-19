package dev.realwalkers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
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
public final class RobotFoodHud {
   @SubscribeEvent
   public static void hideFood(Pre var0) {
      LocalPlayer var1 = Minecraft.getInstance().player;
      if (var1 != null && (RobotBody.active(var1) || LineageTraits.independentOfFood(LineageClient.read(var1))) && var0.getName().equals(VanillaGuiLayers.FOOD_LEVEL)) {
         var0.setCanceled(true);
      }
   }
}
