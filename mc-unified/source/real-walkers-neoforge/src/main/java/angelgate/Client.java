package angelgate;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers;
import net.neoforged.neoforge.client.model.data.ModelData;

@EventBusSubscriber(
   modid = "realwalkers",
   value = {Dist.CLIENT},
   bus = Bus.MOD
)
public final class Client {
   @SubscribeEvent
   public static void register(RegisterRenderers var0) {
      var0.registerBlockEntityRenderer((BlockEntityType)Gate.PANE_ENTITY.get(), var0x -> new Client.PaneRenderer());
   }

   static final class PaneRenderer implements BlockEntityRenderer<Gate.PaneEntity> {
      public void render(Gate.PaneEntity var1, float var2, PoseStack var3, MultiBufferSource var4, int var5, int var6) {
         Minecraft var7 = Minecraft.getInstance();
         if (Gate.angel(var7.player)) {
            var3.pushPose();
            var3.translate(0.0, 0.0625, 0.0);
            var3.scale(1.0F, 0.125F, 1.0F);
            var7.getBlockRenderer()
               .renderSingleBlock(Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState(), var3, var4, 15728880, var6, ModelData.EMPTY, RenderType.translucent());
            var3.popPose();
         }
      }
   }
}
