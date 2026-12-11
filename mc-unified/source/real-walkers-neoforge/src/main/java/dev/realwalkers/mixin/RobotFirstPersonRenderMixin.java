package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.realwalkers.RobotBody;
import dev.realwalkers.RobotBodyRender;
import dev.realwalkers.RobotCameraCapture;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({PlayerRenderer.class})
abstract class RobotFirstPersonRenderMixin {
   @WrapOperation(
      method = {"renderHand"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/model/geom/ModelPart;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"
      )}
   )
   private void realwalkers$armMesh(
      ModelPart var1,
      PoseStack var2,
      VertexConsumer var3,
      int var4,
      int var5,
      Operation<Void> var6,
      @Local(argsOnly = true) AbstractClientPlayer var7,
      @Local(argsOnly = true) MultiBufferSource var8,
      @Local(argsOnly = true,ordinal = 0) ModelPart var9
   ) {
      if (!RobotCameraCapture.PROBE.get() && RobotBody.active(var7)) {
         if (var1 == var9) {
            RobotBodyRender.drawFirstPersonArm(var7, var9 == ((PlayerModel)((PlayerRenderer)(Object)this).getModel()).rightArm, var9, var2, var8, var4, var5);
         }
      } else {
         var6.call(new Object[]{var1, var2, var3, var4, var5});
      }
   }
}
