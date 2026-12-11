package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.PlayerSkin.Model;
import net.neoforged.fml.ModList;
import strm.touchnmotion.footgrounding.compat.FootGrounding;
import traben.entity_model_features.EMFAnimationApi;

public final class PlayerNightmareRender {
   private static final boolean TOUCH = ModList.get().isLoaded("touch_n_motion");
   private static EntityModelSet owner;
   private static NightmareModel<AbstractClientPlayer> wide;
   private static NightmareModel<AbstractClientPlayer> slim;

   public static boolean draw(AbstractClientPlayer var0, PlayerModel<?> var1, PoseStack var2, MultiBufferSource var3, int var4, int var5, float var6) {
      if (!(var0 instanceof WalkerPlayerView) && !var0.isInvisible() && !var0.isSpectator()) {
         int var7 = PlayerNightmareState.rank(var0);
         if (var7 == 5) {
            if (TOUCH) {
               PlayerNightmareRender.TouchLegs.ferryman(var0, var1);
            }

            var1.renderToBuffer(var2, var3.getBuffer(RenderType.entityTranslucentCull(var0.getSkin().texture())), var4, var5, -959849245);
            FerrymanLayer.render(var2, var3, var1, var0, var4, (float)var0.tickCount + var6);
            return true;
         } else if (var7 == 6) {
            if (TOUCH) {
               PlayerNightmareRender.TouchLegs.ferryman(var0, var1);
            }

            var1.renderToBuffer(var2, var3.getBuffer(RenderType.entityTranslucentCull(var0.getSkin().texture())), var4, var5, -2108994976);
            ReaperFog.render(var2, var3, var1, var0, var4, (float)var0.tickCount + var6);
            return true;
         } else if (var7 != 4) {
            return false;
         } else {
            EntityModelSet var8 = Minecraft.getInstance().getEntityModels();
            if (owner != var8) {
               owner = var8;
               wide = null;
               slim = null;
            }

            PlayerSkin var9 = var0.getSkin();
            boolean var10 = var9.model() == Model.SLIM;
            if (var10 && slim == null) {
               slim = new NightmareModel(owner.bakeLayer(ModelLayers.PLAYER_SLIM), true);
            }

            if (!var10 && wide == null) {
               wide = new NightmareModel(owner.bakeLayer(ModelLayers.PLAYER), false);
            }

            NightmareModel var11 = var10 ? slim : wide;
            var11.sample(var0, var0.walkAnimation.speed(var6), (float)var0.tickCount + var6);
            var11.readFinalPose(var1);
            if (TOUCH) {
               PlayerNightmareRender.TouchLegs.apply(var0, var1, var11);
            }

            var11.renderToBuffer(var2, var3.getBuffer(RenderType.entityTranslucentCull(var9.texture())), var4, var5, -1);
            var11.shadows(var2, var3, var4);
            return true;
         }
      } else {
         return false;
      }
   }

   private static final class TouchLegs {
      private static final boolean TRACE = Boolean.getBoolean("realwalkers.traceNightmareMotion");
      private static int lastTick = Integer.MIN_VALUE;

      private static Function<String, ModelPart> playerBones(PlayerModel<?> var0) {
         return var1 -> {
            return switch (var1) {
               case "head" -> var0.head;
               case "body" -> var0.body;
               case "left_arm" -> var0.leftArm;
               case "right_arm" -> var0.rightArm;
               case "left_leg" -> var0.leftLeg;
               case "right_leg" -> var0.rightLeg;
               default -> null;
            };
         };
      }

      static void ferryman(AbstractClientPlayer var0, PlayerModel<?> var1) {
         if (!EMFAnimationApi.isModelAnimatedByEMF(var1)) {
            Function var2 = playerBones(var1);
            FootGrounding.recordAnimated(var0.getUUID(), var2);
            float var3 = var1.rightLeg.y;
            float var4 = var1.leftLeg.y;
            long var5 = TRACE ? System.nanoTime() : 0L;
            FootGrounding.apply(var0.getUUID(), var2);
            if (TRACE && lastTick != var0.tickCount && var0.tickCount % 8 == 0) {
               lastTick = var0.tickCount;
               LogUtils.getLogger()
                  .info(
                     "Real Walkers Touch cloth: tick={} right={} left={} applyMicros={} subtleOnly=true",
                     new Object[]{var0.tickCount, var1.rightLeg.y - var3, var1.leftLeg.y - var4, (System.nanoTime() - var5) / 1000L}
                  );
            }

            var1.jacket.copyFrom(var1.body);
            var1.leftSleeve.copyFrom(var1.leftArm);
            var1.rightSleeve.copyFrom(var1.rightArm);
            var1.leftPants.copyFrom(var1.leftLeg);
            var1.rightPants.copyFrom(var1.rightLeg);
         }
      }

      static void apply(AbstractClientPlayer var0, PlayerModel<?> var1, NightmareModel<?> var2) {
         if (!EMFAnimationApi.isModelAnimatedByEMF(var1)) {
            Function var3 = var2.touchParts();
            FootGrounding.recordAnimated(var0.getUUID(), var3);
            float var4 = var2.rightLeg.xRot;
            float var5 = var2.rightLeg.y;
            FootGrounding.apply(var0.getUUID(), var3);
            if (TRACE && var0.tickCount != lastTick && var0.tickCount % 10 == 0) {
               lastTick = var0.tickCount;
               LogUtils.getLogger()
                  .info(
                     "Nightmare Touch: tick={} rightLegYDelta={} rightLegXRotDelta={}",
                     new Object[]{var0.tickCount, var2.rightLeg.y - var5, var2.rightLeg.xRot - var4}
                  );
            }
         }
      }
   }
}
