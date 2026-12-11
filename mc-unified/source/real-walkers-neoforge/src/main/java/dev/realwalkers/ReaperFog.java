package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;

final class ReaperFog {
   private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/undead/recovery_white.png");
   private static final RenderType FOG = RenderType.entityTranslucentCull(
      ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/undead/reaper_voxel_fog.png")
   );
   private static final RenderType SOLID = RenderType.entityCutoutNoCull(WHITE);
   private static final int[][] FACE = new int[][]{{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
   private static final int[][] N = new int[][]{{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};
   private static final float[] X = new float[]{-1.0F, 1.0F, -0.76F, 0.76F, -0.3F, 0.3F};
   private static final float[] Z = new float[]{0.13F, 0.13F, 0.72F, 0.72F, 0.98F, 0.98F};

   private ReaperFog() {
   }

   static void render(PoseStack var0, MultiBufferSource var1, PlayerModel<?> var2, LivingEntity var3, int var4, float var5) {
      if (!var3.isInvisible()) {
         Entity var6 = Minecraft.getInstance().cameraEntity;
         boolean var7 = var6 != null && var6.distanceToSqr(var3) > 484.0;
         VertexConsumer var8 = var1.getBuffer(FOG);
         float var9 = var5 * 0.079F + (float)(var3.getId() & 31) * 0.31F;
         int var10 = Math.max(var4, 9437328);
         var0.pushPose();
         var2.body.translateAndRotate(var0);

         for (int var11 = 0; var11 < 6; var11++) {
            int var12 = var7 ? 3 : 6;

            for (int var13 = 0; var13 < var12; var13++) {
               float var14 = ((float)var13 + 0.5F) / (float)var12;
               float var15 = var9 + (float)var11 * 1.7F + (float)var13 * 0.84F;
               float var16 = sin(var15) * (0.27F + var14 * 0.72F);
               float var17 = X[var11] * (4.35F + 1.95F * var14) + var16;
               float var18 = var14 * 24.9F - 0.85F + 0.48F * sin(var15 * 0.88F);
               float var19 = Z[var11] * (2.47F + 1.32F * var14) + 0.61F + var14 * var14 * 1.9F;
               float var20 = 1.56F + 0.97F * var14 + (float)(var13 % 2) * 0.4F;
               float var21 = 2.91F + 1.25F * var14;
               float var22 = 1.4F + var14 * 0.82F;
               cube(
                  var8,
                  var0,
                  var17 - var20,
                  var18 - var21 * 0.55F,
                  var19 - var22,
                  var17 + var20,
                  var18 + var21 * 0.55F,
                  var19 + var22,
                  0.049F,
                  0.047F,
                  0.08F,
                  0.83F - var14 * 0.36F,
                  var10
               );
               if (!var7 && var13 >= 2 && var13 % 2 == 0) {
                  float var23 = (float)Math.floor((double)((var17 + X[var11] * 1.92F) * 2.0F)) * 0.5F;
                  float var24 = (float)Math.floor((double)((var18 + 1.55F) * 2.0F)) * 0.5F;
                  float var25 = (float)Math.floor((double)((var19 + 0.85F) * 2.0F)) * 0.5F;

                  for (int var26 = 0; var26 < 3; var26++) {
                     cube(
                        var8,
                        var0,
                        var23 + (float)var26 * 0.51F * X[var11],
                        var24 + (float)var26 * 0.5F,
                        var25,
                        var23 + (float)var26 * 0.51F * X[var11] + 0.5F,
                        var24 + (float)var26 * 0.5F + 0.5F,
                        var25 + 0.5F,
                        0.12F,
                        0.082F,
                        0.177F,
                        0.39F - (float)var26 * 0.08F,
                        var10
                     );
                  }
               }
            }
         }

         for (byte var27 = -1; var27 <= 1; var27 += 2) {
            for (int var29 = 0; var29 < (var7 ? 3 : 6); var29++) {
               float var31 = var7 ? (float)var29 * 1.7F : (float)var29;
               float var33 = 1.0F + var31 * 3.65F + 0.2F * sin(var9 + var31 * 0.79F + (float)var27);
               float var35 = (float)var27 * (1.82F + 0.095F * var31) + 0.33F * sin(var9 + (float)var27 + var31 * 0.81F);
               float var37 = -2.86F - 0.26F * var31;
               cube(
                  var8,
                  var0,
                  var35 - 1.92F,
                  var33 - 1.39F,
                  var37 - 0.48F,
                  var35 + 1.92F,
                  var33 + 2.95F,
                  var37 + 0.63F,
                  0.033F,
                  0.029F,
                  0.062F,
                  0.93F - var31 * 0.078F,
                  var10
               );
            }
         }

         var0.popPose();
         if (var2.head.visible) {
            var0.pushPose();
            var2.head.translateAndRotate(var0);

            for (int var34 : new int[]{-1, 1}) {
               float var36 = 0.17F * sin(var9 * 0.92F + (float)var34);
               cube(
                  var8, var0, var34 < 0 ? -5.05F : 3.5F, -8.24F, -3.95F + var36, var34 < 0 ? -3.5F : 5.05F, -1.08F, 4.52F, 0.068F, 0.055F, 0.112F, 0.88F, var10
               );
               cube(var8, var0, var34 < 0 ? -4.61F : 2.54F, -8.91F, -1.35F, var34 < 0 ? -2.54F : 4.61F, -7.71F, 4.82F, 0.086F, 0.073F, 0.136F, 0.84F, var10);
            }

            cube(var8, var0, -3.91F, -8.67F, -4.05F, 3.91F, -7.6F, 4.39F, 0.056F, 0.048F, 0.101F, 0.89F, var10);
            cube(var8, var0, -3.77F, -7.56F, 3.56F, 3.77F, -1.18F, 5.06F, 0.041F, 0.035F, 0.076F, 0.89F, var10);
            cube(var8, var0, -2.33F, -9.78F, -0.24F, 2.33F, -8.48F, 3.91F, 0.079F, 0.062F, 0.126F, 0.74F, var10);
            var0.popPose();
         }

         if (var3.getMainHandItem().isEmpty() && var3.getOffhandItem().isEmpty()) {
            scythe(var0, var1, var2, var3.getMainArm(), var4);
         }
      }
   }

   private static float sin(float var0) {
      return (float)Math.sin((double)var0);
   }

   private static void scythe(PoseStack var0, MultiBufferSource var1, PlayerModel<?> var2, HumanoidArm var3, int var4) {
      ModelPart var5 = var3 == HumanoidArm.RIGHT ? var2.rightArm : var2.leftArm;
      if (var5.visible) {
         VertexConsumer var6 = var1.getBuffer(SOLID);
         var0.pushPose();
         var2.translateToHand(var3, var0);
         var0.translate(0.0, 0.585, -0.16);
         var0.mulPose(Axis.XP.rotation(-var5.xRot * 0.58F));
         var0.mulPose(Axis.ZP.rotationDegrees(var3 == HumanoidArm.RIGHT ? -25.0F : 25.0F));
         if (var3 == HumanoidArm.RIGHT) {
            var0.scale(-1.0F, 1.0F, 1.0F);
         }

         cube(var6, var0, -0.39F, -17.4F, -0.39F, 0.39F, 9.6F, 0.39F, 0.21F, 0.154F, 0.17F, 1.0F, var4);
         cube(var6, var0, -0.58F, -16.7F, -0.49F, 0.58F, -13.9F, 0.49F, 0.49F, 0.42F, 0.5F, 1.0F, var4);
         cube(var6, var0, -0.58F, -2.5F, -0.49F, 0.58F, -0.12F, 0.49F, 0.4F, 0.34F, 0.44F, 1.0F, var4);
         float[] var7 = new float[]{-0.5F, 2.0F, 4.7F, 7.5F, 9.96F};
         float[] var8 = new float[]{-17.3F, -17.02F, -16.24F, -14.8F, -12.62F};
         float[] var9 = new float[]{2.42F, 2.62F, 2.28F, 1.75F, 0.28F};

         for (int var10 = 0; var10 < 4; var10++) {
            blade(var6, var0, var7[var10], var8[var10], var9[var10], var7[var10 + 1], var8[var10 + 1], var9[var10 + 1], -0.24F, var4, 0.47F, 0.56F, 0.65F);
            blade(var6, var0, var7[var10 + 1], var8[var10 + 1], var9[var10 + 1], var7[var10], var8[var10], var9[var10], 0.24F, var4, 0.33F, 0.39F, 0.49F);
            blade(
               var6,
               var0,
               var7[var10],
               var8[var10] + var9[var10] - 0.25F,
               0.23F,
               var7[var10 + 1],
               var8[var10 + 1] + var9[var10 + 1] - 0.2F,
               0.2F,
               -0.26F,
               var4,
               0.69F,
               0.75F,
               0.84F
            );
         }

         var0.popPose();
      }
   }

   private static void blade(
      VertexConsumer var0,
      PoseStack var1,
      float var2,
      float var3,
      float var4,
      float var5,
      float var6,
      float var7,
      float var8,
      int var9,
      float var10,
      float var11,
      float var12
   ) {
      Pose var13 = var1.last();
      float var14 = var8 < 0.0F ? -1.0F : 1.0F;
      vertex(var0, var13, var2, var3, var8, var9, var10, var11, var12, 1.0F, 0.0F, 0.0F, var14);
      vertex(var0, var13, var5, var6, var8, var9, var10, var11, var12, 1.0F, 0.0F, 0.0F, var14);
      vertex(var0, var13, var5, var6 + var7, var8, var9, var10, var11, var12, 1.0F, 0.0F, 0.0F, var14);
      vertex(var0, var13, var2, var3 + var4, var8, var9, var10, var11, var12, 1.0F, 0.0F, 0.0F, var14);
   }

   private static void cube(
      VertexConsumer var0,
      PoseStack var1,
      float var2,
      float var3,
      float var4,
      float var5,
      float var6,
      float var7,
      float var8,
      float var9,
      float var10,
      float var11,
      int var12
   ) {
      Pose var13 = var1.last();

      for (int var14 = 0; var14 < 6; var14++) {
         int[] var15 = N[var14];
         float var16 = var14 == 2 ? 1.15F : (var14 == 3 ? 0.77F : 1.0F);

         for (int var17 = 0; var17 < 4; var17++) {
            int var18 = FACE[var14][var17];
            var0.addVertex(var13, ((var18 & 4) == 0 ? var2 : var5) / 16.0F, ((var18 & 2) == 0 ? var3 : var6) / 16.0F, ((var18 & 1) == 0 ? var4 : var7) / 16.0F)
               .setColor(var8 * var16, var9 * var16, var10 * var16, var11)
               .setUv(var17 != 0 && var17 != 3 ? 1.0F : 0.0F, var17 < 2 ? 0.0F : 1.0F)
               .setOverlay(OverlayTexture.NO_OVERLAY)
               .setLight(var12)
               .setNormal(var13, (float)var15[0], (float)var15[1], (float)var15[2]);
         }
      }
   }

   private static void vertex(
      VertexConsumer var0,
      Pose var1,
      float var2,
      float var3,
      float var4,
      int var5,
      float var6,
      float var7,
      float var8,
      float var9,
      float var10,
      float var11,
      float var12
   ) {
      var0.addVertex(var1, var2 / 16.0F, var3 / 16.0F, var4 / 16.0F)
         .setColor(var6, var7, var8, var9)
         .setUv(0.5F, 0.5F)
         .setOverlay(OverlayTexture.NO_OVERLAY)
         .setLight(var5)
         .setNormal(var1, var10, var11, var12);
   }
}
