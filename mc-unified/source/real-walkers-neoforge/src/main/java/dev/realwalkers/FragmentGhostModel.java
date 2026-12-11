package dev.realwalkers;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;

final class FragmentGhostModel extends PlayerModel<Walker> {
   private final ModelPart[] posed = new ModelPart[]{
      this.head,
      this.hat,
      this.body,
      this.jacket,
      this.leftArm,
      this.leftSleeve,
      this.rightArm,
      this.rightSleeve,
      this.leftLeg,
      this.leftPants,
      this.rightLeg,
      this.rightPants
   };

   FragmentGhostModel(ModelPart var1, boolean var2) {
      super(var1, var2);
   }

   public void setupAnim(Walker var1, float var2, float var3, float var4, float var5, float var6) {
      for (ModelPart var10 : this.posed) {
         var10.resetPose();
      }

      super.setupAnim(var1, var2, var3, var4, var5, var6);
      float var11 = var4 * 0.105F + (float)(var1.getUUID().hashCode() & 0xFF) / 255.0F * 6.283F;
      float var12 = (float)Math.sin((double)(var11 + 0.4F));
      float var13 = (float)Math.cos((double)(var11 * 0.8F));
      float var14 = Math.min(1.0F, Math.abs(var3));
      offset(this.head, this.hat, 0.18F * var13, -2.85F + 0.3F * var12, 0.24F * var13);
      offset(this.body, this.jacket, 0.0F, -0.48F + 0.16F * var12, 0.0F);
      offset(this.rightArm, this.rightSleeve, -2.3F - 0.29F * var12, 0.38F + osc(var11, 1.1F) * 0.44F, 0.2F + 0.33F * var13);
      offset(this.leftArm, this.leftSleeve, 2.25F + 0.23F * var12, 0.48F + osc(var11, 2.4F) * 0.51F, 0.08F - 0.3F * var13);
      offset(this.rightLeg, this.rightPants, -0.62F - 0.13F * var13, 2.55F + osc(var11, 1.3F) * 0.32F, -0.18F + 0.22F * var14);
      offset(this.leftLeg, this.leftPants, 0.6F + 0.14F * var13, 2.72F + osc(var11, 2.1F) * 0.37F, 0.15F - 0.18F * var14);
      this.rightArm.zRot = this.rightArm.zRot - (0.067F + 0.028F * osc(var11, 1.0F));
      this.leftArm.zRot = this.leftArm.zRot + 0.061F + 0.029F * osc(var11, 2.3F);
      this.leftLeg.zRot = this.leftLeg.zRot + 0.045F + 0.017F * osc(var11, 3.3F);
      this.rightLeg.zRot = this.rightLeg.zRot - (0.044F + 0.016F * osc(var11, 4.4F));
      this.rightSleeve.copyFrom(this.rightArm);
      this.leftSleeve.copyFrom(this.leftArm);
      this.rightPants.copyFrom(this.rightLeg);
      this.leftPants.copyFrom(this.leftLeg);
   }

   private static float osc(float var0, float var1) {
      return (float)Math.sin((double)(var0 + var1));
   }

   private static void offset(ModelPart var0, ModelPart var1, float var2, float var3, float var4) {
      var0.x += var2;
      var0.y += var3;
      var0.z += var4;
      var1.copyFrom(var0);
   }
}
