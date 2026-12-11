package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;

final class IsolatedHaloAnchor {
   static void wingPose(PoseStack var0, LivingEntity var1, float var2, float var3, float var4) {
      float var5 = 1.0F - Math.clamp(var4, 0.0F, 1.0F);
      float var6 = Math.clamp(var3, 0.0F, 1.0F) * var5;
      float var7 = var1.isCrouching() ? var5 : 0.0F;
      var0.mulPose(Axis.XP.rotation(0.24F * var7 + (float)Math.sin((double)var2 * 1.25) * 0.065F * var6));
      var0.mulPose(Axis.ZP.rotation((float)Math.sin((double)var2 * 0.66) * 0.075F * var6));
   }

   static void draw(int var0, float var1, PoseStack var2, MultiBufferSource var3) {
      var2.pushPose();

      try {
         var2.translate(0.0, -0.69, 0.0);
         AngelRankHalo.draw(var0, var1, var2, var3);
      } finally {
         var2.popPose();
      }
   }
}
