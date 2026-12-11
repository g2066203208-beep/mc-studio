package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class AngelRankHalo {
   private static final float PIXEL = 0.0625F;
   private static final RenderType LIGHT = RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/halo_white.png"));
   private static final int GOLD = -3102110;
   private static final int LIGHT_GOLD = -1849470;
   private static final int TRIM = -5602490;
   private static final int[][] FACES = new int[][]{{1, 5, 4, 0}, {6, 7, 3, 2}, {2, 3, 1, 0}, {5, 7, 6, 4}, {4, 6, 2, 0}, {3, 7, 5, 1}};
   private static final int[][] NORMAL = new int[][]{{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
   private static final AngelRankHalo.Kit[] KITS = make();
   private static final List<AngelRankHalo.Face> STAR = star();

   private AngelRankHalo() {
   }

   static void draw(int var0, float var1, PoseStack var2, MultiBufferSource var3) {
      if (var0 >= 1 && var0 <= 6) {
         AngelRankHalo.Kit var4 = KITS[var0];
         VertexConsumer var5 = var3.getBuffer(LIGHT);
         float var6 = var1 * 0.05F;
         var2.pushPose();
         var2.mulPose(Axis.YP.rotation(var6 * (0.41F + (float)var0 * 0.045F)));
         if (var0 != 3) {
            var2.mulPose(Axis.ZP.rotation(0.14F + 0.014F * (float)var0));
         }

         mesh(var5, var2.last(), var4.main);
         var2.popPose();
         if (!var4.orbit.isEmpty()) {
            var2.pushPose();
            var2.mulPose(Axis.YP.rotation(-var6 * 0.37F));
            var2.mulPose(Axis.ZP.rotation(var0 == 6 ? 0.86F : 0.16F));
            mesh(var5, var2.last(), var4.orbit);
            var2.popPose();
         }

         if (var0 == 6) {
            var2.pushPose();
            var2.translate(0.0, -0.06F - 0.015F * Math.sin((double)(var6 * 1.4F)), 0.0);
            var2.mulPose(Axis.YP.rotation(var6 * 0.22F));
            mesh(var5, var2.last(), STAR);
            var2.popPose();
         }
      }
   }

   private static AngelRankHalo.Kit[] make() {
      AngelRankHalo.Kit[] var0 = new AngelRankHalo.Kit[7];

      for (int var1 = 1; var1 <= 6; var1++) {
         LinkedHashMap var2 = new LinkedHashMap();
         LinkedHashMap var3 = new LinkedHashMap();
         switch (var1) {
            case 1:
               for (int var12 = -5; var12 <= 5; var12++) {
                  for (int var14 = -5; var14 <= 5; var14++) {
                     int var16 = var14 * var14 + var12 * var12;
                     if (var16 >= 16 && var16 <= 25) {
                        put(var2, var14, 0, var12, -3102110);
                     }
                  }
               }
               break;
            case 2:
               trace(var2, new int[][]{{-5, -6}, {5, -6}, {6, -5}, {6, 5}, {5, 6}, {-5, 6}, {-6, 5}, {-6, -5}}, 0, -1849470);
               break;
            case 3:
               for (int var11 = -5; var11 <= 5; var11++) {
                  for (int var13 = -5; var13 <= 5; var13++) {
                     int var15 = Math.max(Math.abs(var13), Math.abs(var11));
                     int var17 = Math.min(Math.abs(var13), Math.abs(var11));
                     if (var17 == 0 || var17 == 1 && var15 <= 3) {
                        int var18 = var15 < 4 && var15 != 0 ? (var17 == 1 ? -5602490 : -3102110) : -1849470;
                        put(var2, var13, 0, var11, var18);
                     }
                  }
               }
               break;
            case 4:
               trace(var2, new int[][]{{-4, -6}, {4, -6}, {6, -4}, {6, 4}, {4, 6}, {-4, 6}, {-6, 4}, {-6, -4}}, 0, -3102110);

               for (int[] var7 : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                  for (int var8 = -2; var8 <= 2; var8++) {
                     int var9 = 6 * var7[0] + var8 * var7[1];
                     int var10 = 6 * var7[1] + var8 * var7[0];
                     put(var2, var9, -1, var10, -5602490);
                     if (Math.abs(var8) <= 1) {
                        put(var2, var9, -2, var10, -3102110);
                     }

                     if (var8 == 0) {
                        put(var2, var9, -3, var10, -1849470);
                     }
                  }
               }
               break;
            case 5:
               trace(var2, new int[][]{{-4, -7}, {4, -7}, {8, -4}, {8, 4}, {4, 7}, {-4, 7}, {-8, 4}, {-8, -4}}, -1, -3102110);
               trace(var3, new int[][]{{-2, -5}, {2, -5}, {5, -2}, {5, 2}, {2, 5}, {-2, 5}, {-5, 2}, {-5, -2}}, 2, -1849470);
               break;
            case 6:
               trace(var2, new int[][]{{-4, -8}, {4, -8}, {8, -4}, {8, 4}, {4, 8}, {-4, 8}, {-8, 4}, {-8, -4}}, 0, -3102110);
               trace(var3, new int[][]{{-4, -7}, {4, -7}, {7, -4}, {7, 4}, {4, 7}, {-4, 7}, {-7, 4}, {-7, -4}}, -1, -1849470);
               break;
            default:
               throw new IllegalArgumentException();
         }

         var0[var1] = new AngelRankHalo.Kit(faces(var2), faces(var3));
      }

      return var0;
   }

   private static List<AngelRankHalo.Face> star() {
      LinkedHashMap var0 = new LinkedHashMap();

      for (int var1 = -2; var1 <= 2; var1++) {
         for (int var2 = -2; var2 <= 2; var2++) {
            for (int var3 = -2; var3 <= 2; var3++) {
               if (var2 * var2 + var1 * var1 + var3 * var3 <= 7) {
                  put(var0, var2, var1, var3, var1 < 0 ? -1849470 : (var1 == 0 ? -3102110 : -5602490));
               }
            }
         }
      }

      return faces(var0);
   }

   private static void trace(Map<AngelRankHalo.Cell, Integer> var0, int[][] var1, int var2, int var3) {
      for (int var4 = 0; var4 < var1.length; var4++) {
         int[] var5 = var1[var4];
         int[] var6 = var1[(var4 + 1) % var1.length];
         int var7 = var5[0];
         int var8 = var5[1];
         int var9 = Math.abs(var6[0] - var7);
         int var10 = Math.abs(var6[1] - var8);
         int var11 = Integer.compare(var6[0], var7);
         int var12 = Integer.compare(var6[1], var8);
         int var13 = var9 - var10;

         while (var7 != var6[0] || var8 != var6[1]) {
            put(var0, var7, var2, var8, var3);
            int var14 = 2 * var13;
            if (var14 > -var10) {
               var13 -= var10;
               var7 += var11;
            }

            if (var14 < var9) {
               var13 += var9;
               put(var0, var7, var2, var8, var3);
               var8 += var12;
            }
         }

         put(var0, var7, var2, var8, var3);
      }
   }

   private static void put(Map<AngelRankHalo.Cell, Integer> var0, int var1, int var2, int var3, int var4) {
      var0.put(new AngelRankHalo.Cell(var1, var2, var3), var4);
   }

   private static List<AngelRankHalo.Face> faces(Map<AngelRankHalo.Cell, Integer> var0) {
      ArrayList var1 = new ArrayList();

      for (Entry var3 : var0.entrySet()) {
         AngelRankHalo.Cell var4 = (AngelRankHalo.Cell)var3.getKey();

         for (int var5 = 0; var5 < 6; var5++) {
            int[] var6 = NORMAL[var5];
            if (!var0.containsKey(new AngelRankHalo.Cell(var4.x + var6[0], var4.y + var6[1], var4.z + var6[2]))) {
               var1.add(new AngelRankHalo.Face(var4, var5, var5 == 0 ? (Integer)var3.getValue() : shade((Integer)var3.getValue(), var5 == 1 ? 0.76F : 0.88F)));
            }
         }
      }

      return List.copyOf(var1);
   }

   private static int shade(int var0, float var1) {
      return 0xFF000000 | (int)((float)(var0 >>> 16 & 0xFF) * var1) << 16 | (int)((float)(var0 >>> 8 & 0xFF) * var1) << 8 | (int)((float)(var0 & 0xFF) * var1);
   }

   private static void mesh(VertexConsumer var0, Pose var1, List<AngelRankHalo.Face> var2) {
      for (AngelRankHalo.Face var4 : var2) {
         AngelRankHalo.Cell var5 = var4.p;
         int[] var6 = NORMAL[var4.side];

         for (int var10 : FACES[var4.side]) {
            var0.addVertex(
                  var1,
                  ((float)var5.x - 0.5F + (float)((var10 & 1) != 0 ? 1 : 0)) * 0.0625F,
                  (float)(var5.y + ((var10 & 2) != 0 ? 1 : 0)) * 0.0625F,
                  ((float)var5.z - 0.5F + (float)((var10 & 4) != 0 ? 1 : 0)) * 0.0625F
               )
               .setColor(var4.color)
               .setUv(0.5F, 0.5F)
               .setOverlay(OverlayTexture.NO_OVERLAY)
               .setLight(15728880)
               .setNormal(var1, (float)var6[0], (float)var6[1], (float)var6[2]);
         }
      }
   }

   private static record Cell(int x, int y, int z) {
   }

   private static record Face(AngelRankHalo.Cell p, int side, int color) {
   }

   private static record Kit(List<AngelRankHalo.Face> main, List<AngelRankHalo.Face> orbit) {
   }
}
