package dev.realwalkers;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;

@EventBusSubscriber(
   modid = "realwalkers",
   value = {Dist.CLIENT}
)
public final class ActorRender {
   private static final RenderType MATERIAL = RenderType.create(
      "realwalkers_actors",
      DefaultVertexFormat.POSITION_COLOR,
      Mode.QUADS,
      1048576,
      false,
      false,
      CompositeState.builder()
         .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
         .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
         .setCullState(RenderStateShard.CULL)
         .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
         .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
         .createCompositeState(false)
   );
   private static final boolean TRACE = Boolean.getBoolean("realwalkers.actorTrace");
   private static int frames;
   private static ByteBufferBuilder bytes;
   private static BufferSource buffers;
   private static final int[] OUTFITS = new int[]{
      12210246, 4089742, 6256969, 8942155, 9791648, 3113339, 10972484, 6517120, 12683928, 4153417, 10653245, 6248588, 11755057, 5208473, 7430481, 4411741
   };
   private static final int[] SKINS = new int[]{14332042, 12289375, 8675397, 15318430};
   private static final int[] HAIRS = new int[]{5781287, 3680551, 2630185, 12484943};
   private static final int[][] FACES = new int[][]{{0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}};
   private static final float[] SHADE = new float[]{0.77F, 0.85F, 0.59F, 1.0F, 0.71F, 0.93F};

   @SubscribeEvent
   public static void disconnected(LoggingOut var0) {
      ActorSync.clearClient();
      if (bytes != null) {
         bytes.close();
         bytes = null;
         buffers = null;
      }

      frames = 0;
   }

   @SubscribeEvent
   public static void frame(RenderLevelStageEvent var0) {
      if (var0.getStage() == Stage.AFTER_ENTITIES) {
         ActorSync.Snapshot var1 = ActorSync.view();
         ClientLevel var2 = Minecraft.getInstance().level;
         if (var1 != null && var2 != null && !var1.cast().isEmpty() && var1.dimension().equals(var2.dimension().location())) {
            long var3 = TRACE ? System.nanoTime() : 0L;
            Vec3 var5 = var0.getCamera().getPosition();
            Frustum var6 = var0.getFrustum();
            double var7 = Math.max(32.0, (double)Minecraft.getInstance().options.getEffectiveRenderDistance() * 16.0);
            double var9 = var7 * var7;
            double var11 = (double)((float)var2.getGameTime() + var0.getPartialTick().getGameTimeDeltaPartialTick(true));
            float var13 = 0.44F + 0.56F * (1.0F - (float)var2.getSkyDarken() / 15.0F);
            VertexConsumer var14 = null;
            int var15 = 0;
            int var16 = 0;
            int var17 = 0;

            for (ActorStage.Cast var19 : var1.cast()) {
               double var20 = (double)(var19.endX() - var19.x());
               double var22 = (double)(var19.endZ() - var19.z());
               double var24 = (double)var19.x() + 0.5;
               double var26 = (double)var19.z() + 0.5;
               if (!(distanceToInterval(var5.x, var24, var24 + var20) > var7) && !(distanceToInterval(var5.z, var26, var26 + var22) > var7)) {
                  ActorRenderMotion.Pose var28 = ActorRenderMotion.sample(var20, var22, var19.phase(), var19.id(), var11);
                  double var29 = var24 + var20 * (double)var28.fraction();
                  double var31 = (double)var19.y();
                  double var33 = var26 + var22 * (double)var28.fraction();
                  double var35 = var29 - var5.x;
                  double var37 = var31 - var5.y;
                  double var39 = var33 - var5.z;
                  double var41 = var35 * var35 + var37 * var37 + var39 * var39;
                  if (!(var41 > var9)
                     && var2.hasChunk(Mth.floor(var29) >> 4, Mth.floor(var33) >> 4)
                     && var6.isVisible(new AABB(var29 - 0.65, var31 - 0.05, var33 - 0.65, var29 + 0.65, var31 + 1.95, var33 + 0.65))) {
                     if (var14 == null) {
                        if (buffers == null) {
                           bytes = new ByteBufferBuilder(1048576);
                           buffers = MultiBufferSource.immediate(bytes);
                        }

                        var14 = buffers.getBuffer(MATERIAL);
                     }

                     int var43 = var41 < 576.0 ? 0 : (var41 < 3600.0 ? 1 : 2);
                     if (var43 == 0) {
                        var15++;
                     } else if (var43 == 1) {
                        var16++;
                     } else {
                        var17++;
                     }

                     draw(var14, (float)var35, (float)var37, (float)var39, var28, var19.palette(), var19.id(), var43, var13);
                  }
               }
            }

            if (var14 != null) {
               buffers.endBatch(MATERIAL);
            }

            if (TRACE && ++frames % 160 == 1) {
               LogUtils.getLogger()
                  .info(
                     "[Actors] frame scene={} visible={} near={} mid={} far={} drawBatches={} renderCpuMs={}",
                     new Object[]{
                        var1.cast().size(), var15 + var16 + var17, var15, var16, var17, var14 == null ? 0 : 1, (double)(System.nanoTime() - var3) / 1000000.0
                     }
                  );
            }
         }
      }
   }

   private static double distanceToInterval(double var0, double var2, double var4) {
      return Math.max(0.0, Math.max(Math.min(var2, var4) - var0, var0 - Math.max(var2, var4)));
   }

   private static void draw(VertexConsumer var0, float var1, float var2, float var3, ActorRenderMotion.Pose var4, int var5, int var6, int var7, float var8) {
      int var9 = SKINS[(var6 ^ var6 >>> 4) & 3];
      int var10 = HAIRS[(var6 ^ var6 >>> 4) & 3];
      int var11 = var5 == 16 ? 8089696 : OUTFITS[var5];
      int var12 = 3555922;
      float var13 = Mth.sin(var4.yaw());
      float var14 = Mth.cos(var4.yaw());
      if (var7 == 2) {
         box(var0, var1, var2, var3, var13, var14, -0.24F, 0.03F, -0.14F, 0.24F, 0.85F, 0.14F, 0.0F, 0.0F, var12, var8);
         box(var0, var1, var2, var3, var13, var14, -0.33F, 0.78F, -0.16F, 0.33F, 1.34F, 0.16F, 0.0F, 0.0F, var11, var8);
         box(var0, var1, var2, var3, var13, var14, -0.23F, 1.34F, -0.2F, 0.23F, 1.79F, 0.22F, 0.0F, 0.0F, var9, var8);
      } else {
         float var15 = var7 == 0 ? var4.bob() : 0.0F;
         var2 += var15;
         box(var0, var1, var2, var3, var13, var14, -0.23F, 0.68F, -0.145F, 0.23F, 1.36F, 0.145F, 0.0F, 0.0F, var11, var8);
         box(var0, var1, var2, var3, var13, var14, -0.208F, 1.36F, -0.192F, 0.208F, 1.76F, 0.212F, 0.0F, 0.0F, var9, var8);
         box(var0, var1, var2, var3, var13, var14, -0.215F, 1.67F, -0.2F, 0.215F, 1.8F, 0.22F, 0.0F, 0.0F, var10, var8);
         float var16 = var7 == 0 ? var4.stride() : var4.stride() * 0.52F;
         box(var0, var1, var2, var3, var13, var14, -0.218F, 0.02F, -0.12F, -0.016F, 0.73F, 0.14F, 0.73F, var16, var12, var8);
         box(var0, var1, var2, var3, var13, var14, 0.016F, 0.02F, -0.12F, 0.218F, 0.73F, 0.14F, 0.73F, -var16, var12, var8);
         arm(var0, var1, var2, var3, var13, var14, -0.395F, -0.237F, var7 == 0 ? var4.left() : var16 * 0.58F, var11, var9, var7, var8);
         arm(var0, var1, var2, var3, var13, var14, 0.237F, 0.395F, var7 == 0 ? var4.right() : -var16 * 0.58F, var11, var9, var7, var8);
         if (var7 == 0) {
            box(var0, var1, var2, var3, var13, var14, -0.125F, 1.51F, 0.212F, -0.055F, 1.56F, 0.219F, 0.0F, 0.0F, 3486526, var8);
            box(var0, var1, var2, var3, var13, var14, 0.055F, 1.51F, 0.212F, 0.125F, 1.56F, 0.219F, 0.0F, 0.0F, 3486526, var8);
         }
      }
   }

   private static void arm(
      VertexConsumer var0,
      float var1,
      float var2,
      float var3,
      float var4,
      float var5,
      float var6,
      float var7,
      float var8,
      int var9,
      int var10,
      int var11,
      float var12
   ) {
      if (var11 == 0) {
         box(var0, var1, var2, var3, var4, var5, var6, 0.86F, -0.09F, var7, 1.31F, 0.09F, 1.28F, var8, var9, var12);
         box(var0, var1, var2, var3, var4, var5, var6, 0.69F, -0.089F, var7, 0.86F, 0.089F, 1.28F, var8, var10, var12);
      } else {
         box(var0, var1, var2, var3, var4, var5, var6, 0.69F, -0.09F, var7, 1.31F, 0.09F, 1.28F, var8, var9, var12);
      }
   }

   private static void box(
      VertexConsumer var0,
      float var1,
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
      float var12,
      float var13,
      int var14,
      float var15
   ) {
      float var16 = var13 == 0.0F ? 1.0F : Mth.cos(var13);
      float var17 = var13 == 0.0F ? 0.0F : Mth.sin(var13);

      for (int var18 = 0; var18 < 6; var18++) {
         int var19 = shade(var14, SHADE[var18] * var15);

         for (int var23 : FACES[var18]) {
            float var24 = (var23 & 1) == 0 ? var6 : var9;
            float var25 = ((var23 & 2) == 0 ? var7 : var10) - var12;
            float var26 = (var23 & 4) == 0 ? var8 : var11;
            float var27 = var26 * var16 + var25 * var17;
            var0.addVertex(var1 + var24 * var5 + var27 * var4, var2 + var12 + var25 * var16 - var26 * var17, var3 + var27 * var5 - var24 * var4)
               .setColor(var19);
         }
      }
   }

   private static int shade(int var0, float var1) {
      return 0xFF000000 | (int)((float)(var0 >>> 16) * var1) << 16 | (int)((float)(var0 >>> 8 & 0xFF) * var1) << 8 | (int)((float)(var0 & 0xFF) * var1);
   }

   private ActorRender() {
   }
}
