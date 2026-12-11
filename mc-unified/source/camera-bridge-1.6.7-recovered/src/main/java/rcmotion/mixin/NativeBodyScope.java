package rcmotion.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.xtracr.realcamera.RealCameraCore;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rcmotion.Context;

@Mixin(
   targets = {"com.xtracr.realcamera.RealCameraCore"},
   remap = false
)
abstract class NativeBodyScope {
   @WrapOperation(
      method = {"computeCamera"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
      )}
   )
   private static void rcmotion_capture(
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
      Minecraft var14 = Minecraft.getInstance();
      if (RealCameraCore.isRendering() && var1 == var14.player && var1 == var14.getCameraEntity() && var14.options.getCameraType().isFirstPerson()) {
         UUID var15 = Context.CAPTURE.get();
         Context.CAPTURE.set(var1.getUUID());

         try {
            var13.call(new Object[]{var0, var1, var2, var4, var6, var8, var9, var10, var11, var12});
         } finally {
            if (var15 == null) {
               Context.CAPTURE.remove();
            } else {
               Context.CAPTURE.set(var15);
            }
         }
      } else {
         var13.call(new Object[]{var0, var1, var2, var4, var6, var8, var9, var10, var11, var12});
      }
   }

   @WrapOperation(
      method = {"renderCameraEntity"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
      )}
   )
   private static void rcmotion_render(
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
      Minecraft var14 = Minecraft.getInstance();
      if (var1 == var14.player && var1 == var14.getCameraEntity() && var14.options.getCameraType().isFirstPerson()) {
         Context.NativeDraw var15 = Context.DRAW.get();
         Matrix4f var16 = new Matrix4f(var10.last().pose()).invert();
         if (!var16.isFinite()) {
            var13.call(new Object[]{var0, var1, var2, var4, var6, var8, var9, var10, var11, var12});
         } else {
            Vec3 var17 = var1.getPosition(var9).subtract(var2, var4, var6);
            Context.DRAW.set(new Context.NativeDraw(var1.getUUID(), var16, var17));

            try {
               var13.call(new Object[]{var0, var1, var2, var4, var6, var8, var9, var10, var11, var12});
            } finally {
               if (var15 == null) {
                  Context.DRAW.remove();
               } else {
                  Context.DRAW.set(var15);
               }
            }
         }
      } else {
         var13.call(new Object[]{var0, var1, var2, var4, var6, var8, var9, var10, var11, var12});
      }
   }
}
