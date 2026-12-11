package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.realwalkers.RobotCameraCapture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(
   targets = {"com.xtracr.realcamera.RealCameraCore"},
   remap = false
)
abstract class RobotRealCameraMixin {
   @WrapOperation(
      method = {"computeCamera"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
      )},
      require = 0
   )
   private static void realwalkers$preserveSkinOnlyForProbe(
      EntityRenderDispatcher var0,
      Entity var1,
      double var2,
      double var4,
      double var6,
      float var8,
      float var9,
      PoseStack var10,
      MultiBufferSource var11,
      int var12,
      Operation<Void> var13
   ) {
      boolean var14 = RobotCameraCapture.PROBE.get();
      RobotCameraCapture.PROBE.set(true);

      try {
         var13.call(new Object[]{var0, var1, var2, var4, var6, var8, var9, var10, var11, var12});
      } finally {
         RobotCameraCapture.PROBE.set(var14);
      }
   }
}
