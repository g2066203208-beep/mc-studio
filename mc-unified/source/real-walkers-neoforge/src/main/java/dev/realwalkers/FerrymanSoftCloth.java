package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import org.joml.Vector3f;

final class FerrymanSoftCloth {
   private static final int NIGHT = -14078655;
   private static final int FOLD = -13287852;
   private static final int DARK = -14669255;
   private static final int BLUE = -8872273;
   private static final int LINEN = -4928820;
   private static final int[] EDGE = new int[]{0, 1, 0, 2, 0, 4, 1, 3, 1, 5, 2, 3, 2, 6, 3, 7, 4, 5, 4, 6, 5, 7, 6, 7};
   private static final int ROWS = 7;
   private static final int COLS = 8;
   private static final float[] ENVELOPE = new float[28];
   private static final float[] POINTS = new float[189];
   private static final float[] LEGS = new float[48];
   private static final Matrix4f UNDO = new Matrix4f();
   private static final Vector3f TMP = new Vector3f();
   private static final Vector3f A = new Vector3f();
   private static final Vector3f B = new Vector3f();
   private static final Vector3f N = new Vector3f();

   private FerrymanSoftCloth() {
   }

   static void draw(PoseStack var0, VertexConsumer var1, PlayerModel<?> var2, int var3, float var4, int var5, boolean var6) {
      if (var2.head.visible) {
         var0.pushPose();
         var2.head.translateAndRotate(var0);
         face(var1, var0, var3, -14078655, -4.35F, -8.22F, -3.7F, 4.35F, -8.22F, -3.7F, 4.08F, -8.58F, 2.53F, -4.08F, -8.58F, 2.53F);
         face(var1, var0, var3, -14669255, -4.08F, -8.58F, 2.53F, 4.08F, -8.58F, 2.53F, 3.67F, -7.83F, 4.39F, -3.67F, -7.83F, 4.39F);
         face(var1, var0, var3, -14669255, -3.67F, -7.83F, 4.39F, 3.67F, -7.83F, 4.39F, 3.54F, -0.67F, 4.36F, -3.54F, -0.67F, 4.36F);

         for (byte var7 = -1; var7 <= 1; var7 += 2) {
            face(
               var1,
               var0,
               var3,
               -14078655,
               (float)var7 * 4.35F,
               -8.22F,
               -3.7F,
               (float)var7 * 4.52F,
               -7.5F,
               2.42F,
               (float)var7 * 4.31F,
               -0.78F,
               2.59F,
               (float)var7 * 4.18F,
               -2.55F,
               -3.47F
            );
            face(
               var1,
               var0,
               var3,
               -13287852,
               (float)var7 * 4.52F,
               -7.5F,
               2.42F,
               (float)var7 * 3.67F,
               -7.83F,
               4.39F,
               (float)var7 * 3.54F,
               -0.67F,
               4.36F,
               (float)var7 * 4.31F,
               -0.78F,
               2.59F
            );
         }

         var0.popPose();
      }

      if (var2.body.visible) {
         var0.pushPose();
         var2.body.translateAndRotate(var0);
         UNDO.set(var0.last().pose()).invert();
         var0.popPose();
         leg(var0, var2.rightLeg, 0);
         leg(var0, var2.leftLeg, 24);
         var0.pushPose();
         var2.body.translateAndRotate(var0);
         chest(var1, var0, var3);
         skirt(var1, var0, var3, var4, var5);
         var0.popPose();
      }

      sleeve(var1, var0, var3, var2.rightArm, -1, var6, var4);
      sleeve(var1, var0, var3, var2.leftArm, 1, var6, var4 + 0.9F);
   }

   private static void chest(VertexConsumer var0, PoseStack var1, int var2) {
      face(var0, var1, var2, -13287852, -3.72F, -0.2F, -2.43F, 3.72F, -0.2F, -2.43F, 3.88F, 8.66F, -2.51F, -3.88F, 8.66F, -2.51F);
      face(var0, var1, var2, -14669255, -4.23F, -0.18F, 2.38F, 4.23F, -0.18F, 2.38F, 4.35F, 9.84F, 2.54F, -4.35F, 9.84F, 2.54F);

      for (byte var3 = -1; var3 <= 1; var3 += 2) {
         face(
            var0,
            var1,
            var2,
            -14078655,
            (float)var3 * 4.3F,
            -0.1F,
            -2.35F,
            (float)var3 * 4.3F,
            -0.1F,
            2.45F,
            (float)var3 * 4.42F,
            10.4F,
            2.59F,
            (float)var3 * 4.42F,
            10.4F,
            -2.5F
         );
         face(
            var0,
            var1,
            var2,
            -8872273,
            (float)var3 * 3.43F,
            0.61F,
            -2.51F,
            (float)var3 * 2.75F,
            0.59F,
            -2.55F,
            (float)var3 * 0.68F,
            6.34F,
            -2.6F,
            (float)var3 * 1.32F,
            6.31F,
            -2.58F
         );
         face(
            var0,
            var1,
            var2,
            -14078655,
            (float)var3 * 0.88F,
            8.86F,
            -2.7F,
            (float)var3 * 4.36F,
            8.88F,
            -2.68F,
            (float)var3 * 4.43F,
            10.21F,
            -2.7F,
            (float)var3 * 0.88F,
            10.21F,
            -2.69F
         );
      }

      face(var0, var1, var2, -7899046, -0.78F, 8.88F, -2.77F, 0.78F, 8.88F, -2.77F, 0.78F, 10.17F, -2.78F, -0.78F, 10.17F, -2.78F);
   }

   private static void sleeve(VertexConsumer var0, PoseStack var1, int var2, ModelPart var3, int var4, boolean var5, float var6) {
      if (var3.visible) {
         float var7 = (float)var4 * (var5 ? 2.34F : 3.3F);
         float var8 = (float)(-var4) * 0.39F;
         float var9 = 0.19F * (float)Math.sin((double)(var6 * 0.14F));
         var1.pushPose();
         var3.translateAndRotate(var1);

         for (byte var10 = -1; var10 <= 1; var10 += 2) {
            face(
               var0,
               var1,
               var2,
               -14078655,
               var8,
               -1.84F,
               (float)var10 * 2.29F,
               var7,
               -1.92F,
               (float)var10 * 2.35F,
               var7 + (float)var4 * 0.29F,
               3.05F,
               (float)var10 * 2.49F,
               var8,
               2.88F,
               (float)var10 * 2.29F
            );
            face(
               var0,
               var1,
               var2,
               -13287852,
               var8,
               2.88F,
               (float)var10 * 2.29F,
               var7 + (float)var4 * 0.29F,
               3.05F,
               (float)var10 * 2.49F,
               var7 + (float)var4 * (0.37F + var9),
               7.18F,
               (float)var10 * 2.57F,
               var8,
               6.77F,
               (float)var10 * 2.32F
            );
            face(
               var0,
               var1,
               var2,
               -8872273,
               var8,
               6.62F,
               (float)var10 * 2.36F,
               var7 + (float)var4 * (0.37F + var9),
               6.93F,
               (float)var10 * 2.6F,
               var7 + (float)var4 * (0.37F + var9),
               7.19F,
               (float)var10 * 2.6F,
               var8,
               6.9F,
               (float)var10 * 2.36F
            );
         }

         face(
            var0,
            var1,
            var2,
            -14078655,
            var7,
            -1.92F,
            -2.35F,
            var7,
            -1.92F,
            2.35F,
            var7 + (float)var4 * (0.36F + var9),
            7.18F,
            2.6F,
            var7 + (float)var4 * (0.36F + var9),
            7.18F,
            -2.6F
         );
         var1.popPose();
      }
   }

   private static void leg(PoseStack var0, ModelPart var1, int var2) {
      var0.pushPose();
      var1.translateAndRotate(var0);
      Matrix4f var3 = var0.last().pose();

      for (int var4 = 0; var4 < 8; var4++) {
         var3.transformPosition((var4 & 1) == 0 ? -0.14125F : 0.14125F, (var4 & 2) == 0 ? 0.0F : 0.76F, (var4 & 4) == 0 ? -0.14125F : 0.14125F, TMP);
         UNDO.transformPosition(TMP);
         int var5 = var2 + var4 * 3;
         LEGS[var5] = TMP.x * 16.0F;
         LEGS[var5 + 1] = TMP.y * 16.0F;
         LEGS[var5 + 2] = TMP.z * 16.0F;
      }

      var0.popPose();
   }

   private static void skirt(VertexConsumer var0, PoseStack var1, int var2, float var3, int var4) {
      for (int var5 = 0; var5 < 7; var5++) {
         float var6 = (float)var5 / 6.0F;
         float var7 = 10.12F + var6 * 12.85F;
         int var8 = var5 * 4;
         ENVELOPE[var8] = -4.45F - 0.8F * var6;
         ENVELOPE[var8 + 1] = 4.45F + 0.8F * var6;
         ENVELOPE[var8 + 2] = -2.65F - 0.41F * var6;
         ENVELOPE[var8 + 3] = 2.63F + 0.87F * var6;

         for (int var9 = 0; var9 < 2; var9++) {
            for (byte var10 = 0; var10 < EDGE.length; var10 += 2) {
               int var11 = var9 * 24 + EDGE[var10] * 3;
               int var12 = var9 * 24 + EDGE[var10 + 1] * 3;
               float var13 = LEGS[var11 + 1];
               float var14 = LEGS[var12 + 1];
               float var15 = var14 - var13;
               if (!(Math.abs(var15) < 0.001F) && !(var7 < Math.min(var13, var14)) && !(var7 > Math.max(var13, var14))) {
                  float var16 = (var7 - var13) / var15;
                  float var17 = LEGS[var11] + var16 * (LEGS[var12] - LEGS[var11]);
                  float var18 = LEGS[var11 + 2] + var16 * (LEGS[var12 + 2] - LEGS[var11 + 2]);
                  ENVELOPE[var8] = Math.min(ENVELOPE[var8], var17 - 0.5F);
                  ENVELOPE[var8 + 1] = Math.max(ENVELOPE[var8 + 1], var17 + 0.5F);
                  ENVELOPE[var8 + 2] = Math.min(ENVELOPE[var8 + 2], var18 - 0.66F);
                  ENVELOPE[var8 + 3] = Math.max(ENVELOPE[var8 + 3], var18 + 0.66F);
               }
            }
         }

         for (int var23 = 0; var23 <= 8; var23++) {
            float var25 = var6 * var6 * (0.4F + 0.26F * (float)Math.sin((double)(var3 * 0.12F + (float)var23 * 0.93F + (float)(var4 & 3))));
            float var27 = ENVELOPE[var8] - var25;
            float var29 = ENVELOPE[var8 + 1] + var25;
            float var30 = ENVELOPE[var8 + 2] - var25;
            float var31 = ENVELOPE[var8 + 3] + var25;

            float var32 = switch (var23) {
               case 0 -> 0.58F + 0.12F * var6;
               case 1, 2, 3 -> var29;
               case 4 -> 0.0F;
               case 5, 6, 7 -> var27;
               default -> -0.58F - 0.12F * var6;
            };

            float var33 = switch (var23) {
               case 0, 1, 7, 8 -> var30;
               case 2, 6 -> (var30 + var31) * 0.5F;
               default -> var31;
            };
            int var34 = (var5 * 9 + var23) * 3;
            POINTS[var34] = var32;
            POINTS[var34 + 1] = var7 + (var5 == 6 ? 0.22F * (float)Math.sin((double)var23 * 1.8 + (double)(var3 * 0.11F)) : 0.0F);
            POINTS[var34 + 2] = var33;
         }
      }

      for (int var19 = 0; var19 < 6; var19++) {
         for (int var20 = 0; var20 < 8; var20++) {
            int var21 = (var19 * 9 + var20) * 3;
            int var22 = var21 + 3;
            int var24 = var22 + 27;
            int var26 = var24 - 3;
            int var28 = var20 == 0 ? -4928820 : (var20 == 7 ? -8872273 : (var20 != 3 && var20 != 5 ? (var20 % 2 == 0 ? -13287852 : -14078655) : -14669255));
            face(
               var0,
               var1,
               var2,
               var28,
               POINTS[var21],
               POINTS[var21 + 1],
               POINTS[var21 + 2],
               POINTS[var22],
               POINTS[var22 + 1],
               POINTS[var22 + 2],
               POINTS[var24],
               POINTS[var24 + 1],
               POINTS[var24 + 2],
               POINTS[var26],
               POINTS[var26 + 1],
               POINTS[var26 + 2]
            );
         }
      }
   }

   private static void face(
      VertexConsumer var0,
      PoseStack var1,
      int var2,
      int var3,
      float var4,
      float var5,
      float var6,
      float var7,
      float var8,
      float var9,
      float var10,
      float var11,
      float var12,
      float var13,
      float var14,
      float var15
   ) {
      A.set(var7 - var4, var8 - var5, var9 - var6);
      B.set(var13 - var4, var14 - var5, var15 - var6);
      A.cross(B, N);
      if (!(N.lengthSquared() < 1.0E-6F)) {
         N.normalize();
         Pose var16 = var1.last();
         vtx(var0, var16, var4, var5, var6, var3, var2, 0.0F, 0.0F);
         vtx(var0, var16, var7, var8, var9, var3, var2, 1.0F, 0.0F);
         vtx(var0, var16, var10, var11, var12, var3, var2, 1.0F, 1.0F);
         vtx(var0, var16, var13, var14, var15, var3, var2, 0.0F, 1.0F);
      }
   }

   private static void vtx(VertexConsumer var0, Pose var1, float var2, float var3, float var4, int var5, int var6, float var7, float var8) {
      var0.addVertex(var1, var2 / 16.0F, var3 / 16.0F, var4 / 16.0F)
         .setColor(var5)
         .setUv(var7, var8)
         .setOverlay(OverlayTexture.NO_OVERLAY)
         .setLight(var6)
         .setNormal(var1, N.x, N.y, N.z);
   }
}
