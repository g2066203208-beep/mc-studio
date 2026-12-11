package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;

final class IntactGhostModel extends PlayerModel<Walker> {
   private final List<IntactGhostModel.Patch>[][] base;
   private final List<IntactGhostModel.Patch>[][] coat;
   private final ModelPart[] posed = new ModelPart[]{this.rightArm, this.leftArm, this.rightLeg, this.leftLeg};
   private final ModelPart[] shell = new ModelPart[]{this.rightSleeve, this.leftSleeve, this.rightPants, this.leftPants};
   private static final int[][] D = new int[][]{{-1, 0, 0}, {0, 0, -1}, {1, 0, 0}, {0, 0, 1}, {0, -1, 0}, {0, 1, 0}};
   private static final int[][][] C = new int[][][]{
      {{0, 0, 0}, {0, 0, 1}, {0, 1, 1}, {0, 1, 0}},
      {{0, 0, 0}, {0, 1, 0}, {1, 1, 0}, {1, 0, 0}},
      {{1, 0, 0}, {1, 1, 0}, {1, 1, 1}, {1, 0, 1}},
      {{0, 0, 1}, {1, 0, 1}, {1, 1, 1}, {0, 1, 1}},
      {{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}},
      {{0, 1, 0}, {0, 1, 1}, {1, 1, 1}, {1, 1, 0}}
   };
   private int variant;

   IntactGhostModel(ModelPart var1, boolean var2) {
      super(var1, var2);
      this.base = new List[4][12];
      this.coat = new List[4][12];
      int var3 = var2 ? 3 : 4;
      int[] var4 = new int[]{var3, var3, 4, 4};
      int[] var5 = new int[]{var2 ? -2 : -3, -1, -2, -2};
      int[] var6 = new int[]{-2, -2, 0, 0};
      int[] var7 = new int[]{40, 32, 0, 16};
      int[] var8 = new int[]{16, 48, 16, 48};
      int[] var9 = new int[]{40, 48, 0, 0};
      int[] var10 = new int[]{32, 48, 32, 48};

      for (int var11 = 0; var11 < 4; var11++) {
         for (int var12 = 0; var12 < 12; var12++) {
            int[][] var13 = GhostTipProfile.cut(var4[var11], var11 * 47 + var12);
            this.base[var11][var12] = mesh(var4[var11], var5[var11], var6[var11], var7[var11], var8[var11], var13, 0.0F);
            this.coat[var11][var12] = mesh(var4[var11], var5[var11], var6[var11], var9[var11], var10[var11], var13, 0.25F);
         }
      }
   }

   public void setupAnim(Walker var1, float var2, float var3, float var4, float var5, float var6) {
      super.setupAnim(var1, var2, var3, var4, var5, var6);
      this.variant = Math.floorMod(var1.getUUID().hashCode(), 12);
   }

   public void renderToBuffer(PoseStack var1, VertexConsumer var2, int var3, int var4, int var5) {
      int var6 = 13631696;
      this.head.render(var1, var2, Math.max(var3, var6), var4, -2049181955);
      this.hat.render(var1, var2, Math.max(var3, var6), var4, 1441134847);
      this.body.render(var1, var2, Math.max(var3, var6), var4, 1641477372);
      this.jacket.render(var1, var2, Math.max(var3, var6), var4, 937424639);

      for (int var7 = 0; var7 < 4; var7++) {
         draw(var1, var2, this.posed[var7], this.base[var7][this.variant], var4, var7 < 2, false);
         draw(var1, var2, this.shell[var7], this.coat[var7][this.variant], var4, var7 < 2, true);
      }
   }

   private static void draw(PoseStack var0, VertexConsumer var1, ModelPart var2, List<IntactGhostModel.Patch> var3, int var4, boolean var5, boolean var6) {
      if (var2.visible) {
         var0.pushPose();
         var2.translateAndRotate(var0);
         Pose var7 = var0.last();

         for (IntactGhostModel.Patch var9 : var3) {
            int[] var10 = var9.normal;
            float var11 = var10[0] != 0 ? 0.07F : 0.0F;

            for (int var12 = 0; var12 < 4; var12++) {
               float[] var13 = var9.points[var12];
               float var14 = Math.clamp((var13[1] + (float)(var5 ? 2 : 0)) / 12.0F, 0.0F, 1.0F);
               float var15 = (var5 ? 0.41F : 0.31F) - (var5 ? 0.28F : 0.27F) * var14 + var11 * (1.0F - var14 * 0.7F);
               if (var6) {
                  var15 *= 0.52F;
               }

               if (var9.exposed) {
                  var15 *= 0.63F;
               }

               var1.addVertex(var7, var13[0] / 16.0F, var13[1] / 16.0F, var13[2] / 16.0F)
                  .setColor(0.85F, 0.97F, 1.0F, var15)
                  .setUv(var9.uv[var12][0] / 64.0F, var9.uv[var12][1] / 64.0F)
                  .setOverlay(var4)
                  .setLight(13631696)
                  .setNormal(var7, (float)var10[0], (float)var10[1], (float)var10[2]);
            }
         }

         var0.popPose();
      }
   }

   private static boolean has(int var0, int var1, int var2, int var3, int[][] var4) {
      return var0 >= 0 && var0 < var3 && var2 >= 0 && var2 < 4 && var1 >= 0 && var1 < 12 - var4[var2][var0];
   }

   private static List<IntactGhostModel.Patch> mesh(int var0, int var1, int var2, int var3, int var4, int[][] var5, float var6) {
      ArrayList var7 = new ArrayList();

      for (int var8 = 0; var8 < var0; var8++) {
         for (int var9 = 0; var9 < 12; var9++) {
            for (int var10 = 0; var10 < 4; var10++) {
               if (has(var8, var9, var10, var0, var5)) {
                  for (int var11 = 0; var11 < 6; var11++) {
                     int[] var12 = D[var11];
                     int var13 = var8 + var12[0];
                     int var14 = var9 + var12[1];
                     int var15 = var10 + var12[2];
                     if (!has(var13, var14, var15, var0, var5)) {
                        boolean var16 = var13 >= 0 && var13 < var0 && var14 >= 0 && var14 < 12 && var15 >= 0 && var15 < 4;
                        if (!(var6 > 0.0F) || !var16) {
                           float[][] var17 = new float[4][3];
                           float[][] var18 = new float[4][2];

                           for (int var19 = 0; var19 < 4; var19++) {
                              int[] var20 = C[var11][var19];
                              int var21 = var8 + var20[0];
                              int var22 = var9 + var20[1];
                              int var23 = var10 + var20[2];
                              var17[var19] = new float[]{
                                 (float)(var1 + var21) + (float)var12[0] * var6,
                                 (float)(var2 + var22) + (float)var12[1] * var6,
                                 (float)(-2 + var23) + (float)var12[2] * var6
                              };

                              int var24 = switch (var11) {
                                 case 0 -> var3 + 4 - var23;
                                 case 1 -> var3 + 4 + var21;
                                 case 2 -> var3 + 4 + var0 + var23;
                                 case 3 -> var3 + 8 + 2 * var0 - var21;
                                 default -> var3 + 4 + var21 + (var11 == 5 ? var0 : 0);
                              };

                              int var25 = switch (var11) {
                                 case 4 -> var4 + 4 - var23;
                                 case 5 -> var4 + var23;
                                 default -> var4 + 4 + var22;
                              };
                              if (var16 && var11 != 5) {
                                 var24 = var3 + 4 + Math.clamp((long)var21, 0, var0);
                                 var25 = var4 + 4 + Math.clamp((long)var22, 0, 12);
                              }

                              var18[var19] = new float[]{(float)var24, (float)var25};
                           }

                           var7.add(new IntactGhostModel.Patch(var17, var18, var12, var16));
                        }
                     }
                  }
               }
            }
         }
      }

      return List.copyOf(var7);
   }

   private static record Patch(float[][] points, float[][] uv, int[] normal, boolean exposed) {
   }
}
