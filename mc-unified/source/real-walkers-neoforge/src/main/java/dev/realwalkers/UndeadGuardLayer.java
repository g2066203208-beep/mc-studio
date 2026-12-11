package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin.Model;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;

final class UndeadGuardLayer<E extends LivingEntity, M extends HumanoidModel<E>> extends RenderLayer<E, M> {
   private static final RenderType METAL = RenderType.entityCutoutNoCull(
      ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/undead/sealed_armor.png")
   );
   private static final ModelPart KIT = create();

   private static ModelPart create() {
      MeshDefinition var0 = new MeshDefinition();
      PartDefinition var1 = var0.getRoot();
      part(var1, "face", 0, 0, -4.3F, -8.1F, -4.66F, 8.6F, 8.3F, 1.0F);
      part(var1, "right", 0, 16, -3.24F, 5.4F, -2.24F, 4.48F, 4.84F, 4.48F);
      part(var1, "left", 0, 16, -1.24F, 5.4F, -2.24F, 4.48F, 4.84F, 4.48F);
      part(var1, "right_slim", 0, 16, -2.24F, 5.4F, -2.24F, 3.48F, 4.84F, 4.48F);
      part(var1, "left_slim", 0, 16, -1.24F, 5.4F, -2.24F, 3.48F, 4.84F, 4.48F);
      return LayerDefinition.create(var0, 32, 32).bakeRoot();
   }

   private static void part(PartDefinition var0, String var1, int var2, int var3, float var4, float var5, float var6, float var7, float var8, float var9) {
      var0.addOrReplaceChild(var1, CubeListBuilder.create().texOffs(var2, var3).addBox(var4, var5, var6, var7, var8, var9), PartPose.ZERO);
   }

   UndeadGuardLayer(RenderLayerParent<E, M> var1) {
      super(var1);
   }

   private static boolean wearing(LivingEntity var0, EquipmentSlot var1) {
      if (var0.getItemBySlot(var1).getItem() instanceof ArmorItem var2 && var2.getEquipmentSlot() == var1) {
         return true;
      }

      return false;
   }

   public void render(PoseStack var1, MultiBufferSource var2, int var3, E var4, float var5, float var6, float var7, float var8, float var9, float var10) {
      boolean var11;
      label51: {
         if (var4 instanceof WalkerPlayerView var13 && var13.zombieAppearance()) {
            var11 = var13.getSkin().model() == Model.SLIM;
            break label51;
         }

         if (!(var4 instanceof Walker var12) || !var12.isZombieAppearance()) {
            return;
         }

         var11 = UndeadLook.slim(var12.getUUID());
      }

      if (!var4.isInvisible()
         && wearing(var4, EquipmentSlot.HEAD)
         && wearing(var4, EquipmentSlot.CHEST)
         && wearing(var4, EquipmentSlot.LEGS)
         && wearing(var4, EquipmentSlot.FEET)) {
         VertexConsumer var14 = var2.getBuffer(METAL);
         place(((HumanoidModel)this.getParentModel()).head, KIT.getChild("face"), var1, var14, var3);
         place(((HumanoidModel)this.getParentModel()).rightArm, KIT.getChild(var11 ? "right_slim" : "right"), var1, var14, var3);
         place(((HumanoidModel)this.getParentModel()).leftArm, KIT.getChild(var11 ? "left_slim" : "left"), var1, var14, var3);
      }
   }

   private static void place(ModelPart var0, ModelPart var1, PoseStack var2, VertexConsumer var3, int var4) {
      var2.pushPose();
      var0.translateAndRotate(var2);
      var1.render(var2, var3, var4, OverlayTexture.NO_OVERLAY);
      var2.popPose();
   }
}
