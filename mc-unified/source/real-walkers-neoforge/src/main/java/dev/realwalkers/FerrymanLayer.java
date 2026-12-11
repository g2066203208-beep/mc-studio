package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin.Model;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

final class FerrymanLayer {
   private static final ResourceLocation STEVE = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
   private static final ResourceLocation ALEX = ResourceLocation.withDefaultNamespace("textures/entity/player/slim/alex.png");
   private static final RenderType WOVEN = RenderType.entityCutoutNoCull(
      ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/undead/ferryman_weave.png")
   );
   private static final RenderType METAL = RenderType.entityCutoutNoCull(
      ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/undead/recovery_white.png")
   );
   private static EntityModelSet owner;
   private static ItemStack carriedCage;
   private static PlayerModel<LivingEntity> steve;
   private static PlayerModel<LivingEntity> alex;
   private static final int[][] FACES = new int[][]{{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
   private static final int[][] NORMAL = new int[][]{{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};

   private FerrymanLayer() {
   }

   static void render(PoseStack var0, MultiBufferSource var1, PlayerModel<?> var2, LivingEntity var3, int var4, float var5) {
      if (!var3.isInvisible()) {
         attire(var0, var1, var2, var3, var4, var5);
         EntityModelSet var6 = Minecraft.getInstance().getEntityModels();
         if (var6 != owner) {
            owner = var6;
            steve = new PlayerModel(var6.bakeLayer(ModelLayers.PLAYER), false);
            alex = new PlayerModel(var6.bakeLayer(ModelLayers.PLAYER_SLIM), true);
         }

         for (int var7 = 0; var7 < 2; var7++) {
            boolean var8 = var7 == 0;
            float var9 = var8 ? -1.0F : 1.0F;
            float var10 = var5 * 0.065F + (float)var7 * 2.45F + (float)(var3.getUUID().hashCode() & 127) * 0.04F;
            float var11 = var9 * (0.963F + 0.077F * sin(var10 * 1.13F));
            float var12 = -0.171F + 0.076F * sin(var10) + (var8 ? -0.046F : 0.073F);
            float var13 = 0.27F + 0.081F * cos(var10 * 0.86F);
            float var14 = var8 ? 0.447F : 0.465F;
            var0.pushPose();
            var2.body.translateAndRotate(var0);
            PlayerModel var15 = var8 ? alex : steve;
            var15.setAllVisible(true);
            var15.head.yRot = 0.53F * sin(var10 * 0.73F + 0.55F);
            var15.head.xRot = 0.19F * cos(var10 * 1.07F);
            var15.head.zRot = 0.1F * sin(var10 * 0.41F);
            var15.hat.copyFrom(var15.head);
            var15.rightArm.xRot = -0.6F - 0.24F * sin(var10 * 1.25F + 0.55F);
            var15.leftArm.xRot = -0.52F - 0.2F * sin(var10 * 1.27F + 0.85F);
            var15.rightArm.zRot = 0.37F + 0.12F * cos(var10 * 1.27F);
            var15.leftArm.zRot = -0.36F - 0.11F * cos(var10 * 1.29F + 0.23F);
            var15.rightLeg.xRot = 0.27F + 0.11F * sin(var10 * 0.77F + 0.7F);
            var15.leftLeg.xRot = 0.23F + 0.105F * sin(var10 * 0.73F + 0.95F);
            var15.rightLeg.zRot = 0.06F;
            var15.leftLeg.zRot = -0.05F;
            var15.rightSleeve.copyFrom(var15.rightArm);
            var15.leftSleeve.copyFrom(var15.leftArm);
            var15.rightPants.copyFrom(var15.rightLeg);
            var15.leftPants.copyFrom(var15.leftLeg);
            var0.translate(var11, var12, var13);
            var0.mulPose(Axis.YP.rotation(-var9 * 0.24F + 0.3F * sin(var10 * 0.69F)));
            var0.mulPose(Axis.ZP.rotation(0.09F * cos(var10)));
            var0.scale(var14, var14, var14);
            var15.renderToBuffer(
               var0, var1.getBuffer(RenderType.entityTranslucentCull(var8 ? ALEX : STEVE)), Math.max(var4, 12583104), OverlayTexture.NO_OVERLAY, -944775955
            );
            var0.popPose();
         }

         Item var16 = (Item)RestoredUndeadItems.CAGE.get();
         if (!var3.getMainHandItem().is(var16) && !var3.getOffhandItem().is(var16)) {
            HumanoidArm var17 = var3.getMainArm().getOpposite();
            if (var3.getOffhandItem().isEmpty() && (var17 == HumanoidArm.LEFT ? var2.leftArm : var2.rightArm).visible) {
               showCage(var0, var1, var2, var3, var17, var4);
            }
         }
      }
   }

   private static void attire(PoseStack var0, MultiBufferSource var1, PlayerModel<?> var2, LivingEntity var3, int var4, float var5) {
      boolean var6 = var3 instanceof AbstractClientPlayer var7 ? var7.getSkin().model() == Model.SLIM : UndeadLook.slim(var3.getUUID());
      FerrymanSoftCloth.draw(var0, var1.getBuffer(WOVEN), var2, var4, var5, var3.getId(), var6);
   }

   private static float sin(float var0) {
      return (float)Math.sin((double)var0);
   }

   private static float cos(float var0) {
      return (float)Math.cos((double)var0);
   }

   private static void showCage(PoseStack var0, MultiBufferSource var1, PlayerModel<?> var2, LivingEntity var3, HumanoidArm var4, int var5) {
      if (carriedCage == null) {
         carriedCage = new ItemStack((ItemLike)RestoredUndeadItems.CAGE.get());
      }

      boolean var6 = var4 == HumanoidArm.LEFT;
      var0.pushPose();
      var2.translateToHand(var4, var0);
      var0.mulPose(Axis.XP.rotationDegrees(-90.0F));
      var0.mulPose(Axis.YP.rotationDegrees(180.0F));
      var0.translate((float)(var6 ? -1 : 1) / 16.0F, 0.125F, -0.625F);
      Minecraft.getInstance()
         .getEntityRenderDispatcher()
         .getItemInHandRenderer()
         .renderItem(
            var3,
            carriedCage,
            var6 ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
            var6,
            var0,
            var1,
            Math.max(var5, 10485920)
         );
      var0.popPose();
   }

   private static void box(VertexConsumer var0, PoseStack var1, float var2, float var3, float var4, float var5, float var6, float var7, int var8, int var9) {
      Pose var10 = var1.last();

      for (int var11 = 0; var11 < 6; var11++) {
         int[] var12 = NORMAL[var11];

         for (int var16 : FACES[var11]) {
            var0.addVertex(var10, ((var16 & 4) == 0 ? var2 : var5) / 16.0F, ((var16 & 2) == 0 ? var3 : var6) / 16.0F, ((var16 & 1) == 0 ? var4 : var7) / 16.0F)
               .setColor(var8)
               .setUv(0.5F, 0.5F)
               .setOverlay(OverlayTexture.NO_OVERLAY)
               .setLight(var9)
               .setNormal(var10, (float)var12[0], (float)var12[1], (float)var12[2]);
         }
      }
   }
}
