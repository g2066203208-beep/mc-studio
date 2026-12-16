package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;

final class NativeGreetingRenderer extends LivingEntityRenderer<WalkerPlayerView, NativeGreetingRenderer.Model> {
   NativeGreetingRenderer(Context var1, boolean var2) {
      super(var1, new NativeGreetingRenderer.Model(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, var2), 64, 64).bakeRoot(), var2), 0.0F);
      this.addLayer(new ItemInHandLayer(this, var1.getItemInHandRenderer()));
      this.addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<>(
           this,new net.minecraft.client.model.HumanoidModel<>(var1.bakeLayer(net.minecraft.client.model.geom.ModelLayers.PLAYER_INNER_ARMOR)),
           new net.minecraft.client.model.HumanoidModel<>(var1.bakeLayer(net.minecraft.client.model.geom.ModelLayers.PLAYER_OUTER_ARMOR)),
           var1.getModelManager()));
      this.addLayer(new AngelWingsLayer(this));
      this.addLayer(new UndeadGuardLayer(this));
      this.addLayer(new WhiteTowerArmorLayer<>(this));
   }

   public ResourceLocation getTextureLocation(WalkerPlayerView var1) {
      return var1.getSkin().texture();
   }

   protected void scale(WalkerPlayerView var1, PoseStack var2, float var3) {
      var2.scale(0.9375F, 0.9375F, 0.9375F);
   }

   static final class Model extends PlayerModel<WalkerPlayerView> {
      private final ModelPart root;

      Model(ModelPart var1, boolean var2) {
         super(var1, var2);
         this.root = var1;
      }

      public void setupAnim(WalkerPlayerView var1, float var2, float var3, float var4, float var5, float var6) {
         this.root.getAllParts().forEach(ModelPart::resetPose);
         this.head.yRot = var5 * (float) (Math.PI / 180.0);
         this.head.xRot = var6 * (float) (Math.PI / 180.0);
         var1.applyNativeGreeting(this);
         this.hat.copyFrom(this.head);
         this.jacket.copyFrom(this.body);
         this.leftSleeve.copyFrom(this.leftArm);
         this.rightSleeve.copyFrom(this.rightArm);
         this.leftPants.copyFrom(this.leftLeg);
         this.rightPants.copyFrom(this.rightLeg);
      }
   }
}
