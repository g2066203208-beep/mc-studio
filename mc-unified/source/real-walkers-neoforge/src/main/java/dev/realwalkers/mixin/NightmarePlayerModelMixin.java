package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.realwalkers.PlayerNightmareRender;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({LivingEntityRenderer.class})
abstract class NightmarePlayerModelMixin {
   @WrapOperation(
      method = {"render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"
      )}
   )
   private void realwalkers$nightmare(
      EntityModel<?> var1,
      PoseStack var2,
      VertexConsumer var3,
      int var4,
      int var5,
      int var6,
      Operation<Void> var7,
      @Local(argsOnly = true) LivingEntity var8,
      @Local(argsOnly = true) MultiBufferSource var9,
      @Local(argsOnly = true,ordinal = 1) float var10
   ) {
      if (var8 instanceof AbstractClientPlayer var11
         && var1 instanceof PlayerModel var12
         && PlayerNightmareRender.draw(var11, var12, var2, var9, var4, var5, var10)) {
         return;
      }

      var7.call(new Object[]{var1, var2, var3, var4, var5, var6});
   }
}
