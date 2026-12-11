package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

final class UndeadSix {
   private static Context world;
   private static UndeadSix.Spectral wide;
   private static UndeadSix.Spectral slim;
   private static UndeadSix.Spectral fragmentWide;
   private static UndeadSix.Spectral fragmentSlim;
   private static UndeadSix.Spectral nightmareWide;
   private static UndeadSix.Spectral nightmareSlim;
   private static UndeadSix.Spectral reaperWide;
   private static UndeadSix.Spectral reaperSlim;
   private static final ResourceLocation STEVE = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
   private static final ResourceLocation ALEX = ResourceLocation.withDefaultNamespace("textures/entity/player/slim/alex.png");
   private static final ResourceLocation WHITE = tex("recovery_white");
   private static final RenderType MATERIAL = RenderType.entityCutoutNoCull(WHITE);
   private static final RenderType SMOKE = RenderType.entityTranslucent(WHITE);
   private static final int[][] FACE = new int[][]{{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
   private static final int[][] N = new int[][]{{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};

   private static ResourceLocation tex(String var0) {
      return ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/undead/" + var0 + ".png");
   }

   static boolean render(Context var0, Walker var1, float var2, float var3, PoseStack var4, MultiBufferSource var5, int var6) {
      int var7 = SharedCharacterProfile.read(var1).undeadStage();
      if (var7 >= 3 && var7 <= 6) {
         if (world != var0) {
            world = var0;
            wide = new UndeadSix.Spectral(var0, false, false);
            slim = new UndeadSix.Spectral(var0, true, false);
            fragmentWide = new UndeadSix.Spectral(var0, false, true);
            fragmentSlim = new UndeadSix.Spectral(var0, true, true);
            nightmareWide = new UndeadSix.Spectral(var0, false, false, true);
            nightmareSlim = new UndeadSix.Spectral(var0, true, false, true);
            reaperWide = new UndeadSix.Spectral(var0, false, false, false, true);
            reaperSlim = new UndeadSix.Spectral(var0, true, false, false, true);
         }

         boolean var8 = UndeadLook.slim(var1.getUUID());
         UndeadSix.Spectral var9 = var7 == 3
            ? (var8 ? fragmentSlim : fragmentWide)
            : (var7 == 4 ? (var8 ? nightmareSlim : nightmareWide) : (var7 == 6 ? (var8 ? reaperSlim : reaperWide) : (var8 ? slim : wide)));
         var4.pushPose();
         if (var7 == 3 || var7 == 5 || var7 == 6) {
            var4.translate(
               0.0,
               (var7 == 3 ? 0.27 : (var7 == 6 ? 0.24 : 0.17)) + Math.sin((double)((float)var1.tickCount + var3) * 0.11 + (double)var1.getId()) * 0.034,
               0.0
            );
         }

         var9.render(var1, var2, var3, var4, var5, var6);
         var4.popPose();
         return true;
      } else {
         return false;
      }
   }

   private static PlayerModel<Walker> renderModel(Context var0, boolean var1, boolean var2) {
      ModelPart var3 = var0.bakeLayer(var1 ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER);
      return (PlayerModel<Walker>)(var2 ? new IntactGhostModel(var3, var1) : new PlayerModel(var3, var1));
   }

   private static final class ReaperBody extends PlayerModel<Walker> {
      ReaperBody(ModelPart var1, boolean var2) {
         super(var1, var2);
      }

      public void renderToBuffer(PoseStack var1, VertexConsumer var2, int var3, int var4, int var5) {
         super.renderToBuffer(var1, var2, var3, var4, -2108994976);
      }
   }

   private static final class Spectral extends MobRenderer<Walker, PlayerModel<Walker>> {
      private final boolean slim;

      Spectral(Context var1, boolean var2, boolean var3) {
         this(var1, var2, var3, false);
      }

      Spectral(Context var1, boolean var2, boolean var3, boolean var4) {
         this(var1, var2, var3, var4, false);
      }

      Spectral(Context var1, boolean var2, boolean var3, boolean var4, boolean var5) {
         super(
            var1,
            (var5
               ? new UndeadSix.ReaperBody(var1.bakeLayer(var2 ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), var2)
               : (
                  var4
                     ? new NightmareModel(var1.bakeLayer(var2 ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), var2)
                     : UndeadSix.renderModel(var1, var2, var3)
               )),
            0.25F
         );
         this.slim = var2;
         this.addLayer(new ItemInHandLayer(this, var1.getItemInHandRenderer()));
         this.addLayer(
            new RenderLayer<Walker, PlayerModel<Walker>>(this) {
               public void render(
                  PoseStack var1, MultiBufferSource var2, int var3, Walker var4, float var5, float var6, float var7, float var8, float var9, float var10
               ) {
                  PlayerModel var11 = (PlayerModel)this.getParentModel();
                  if (!var4.isInvisible()) {
                     if (var11 instanceof NightmareModel var12) {
                        var12.shadows(var1, var2, var3);
                     }

                     if (var4.undeadStage() == 5) {
                        FerrymanLayer.render(var1, var2, var11, var4, var3, var8);
                     }

                     if (var4.undeadStage() == 6) {
                        ReaperFog.render(var1, var2, var11, var4, var3, var8);
                     }
                  }
               }
            }
         );
      }

      public void render(Walker var1, float var2, float var3, PoseStack var4, MultiBufferSource var5, int var6) {
         if (this.getModel() instanceof NightmareModel var7) {
            var7.beginWalker(var1);

            try {
               super.render(var1, var2, var3, var4, var5, var6);
            } finally {
               var7.endWalker();
            }
         } else {
            super.render(var1, var2, var3, var4, var5, var6);
         }
      }

      protected RenderType getRenderType(Walker var1, boolean var2, boolean var3, boolean var4) {
         if (!var2 || var1.undeadStage() != 3 && var1.undeadStage() != 4 && var1.undeadStage() != 5) {
            return !var2 || var1.undeadStage() != 4 && var1.undeadStage() != 6
               ? super.getRenderType(var1, var2, var3, var4)
               : RenderType.entityTranslucent(this.getTextureLocation(var1));
         } else {
            return RenderType.entityTranslucentCull(this.getTextureLocation(var1));
         }
      }

      public ResourceLocation getTextureLocation(Walker var1) {
         if (var1.undeadStage() >= 3 && var1.undeadStage() <= 6) {
            return this.slim ? UndeadSix.ALEX : UndeadSix.STEVE;
         } else {
            return UndeadSix.tex("recovery_" + var1.undeadStage() + (this.slim ? "_slim" : "_wide"));
         }
      }
   }
}
