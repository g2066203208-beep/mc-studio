package dev.realwalkers.mixin;

import dev.realwalkers.AbyssVeilClient;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
abstract class AbyssFallLimbs {
 @Inject(method="setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",at=@At("TAIL"))
 private void godone$windLimbs(LivingEntity actor,float stride,float amount,float age,float yaw,float pitch,CallbackInfo ci){
  float f=AbyssVeilClient.fallPose(actor);if(f<=0)return;
  var m=(PlayerModel<?>)(Object)this;
  float wind=(float)Math.sin(age*.38), cross=(float)Math.sin(age*.30+1.1);
  m.head.xRot=lerp(f,m.head.xRot,-.30f+wind*.045f);m.head.yRot*=1-.75f*f;
  m.leftArm.xRot=lerp(f,m.leftArm.xRot,.87f+wind*.11f);m.rightArm.xRot=lerp(f,m.rightArm.xRot,.78f-wind*.12f);
  m.leftArm.zRot=lerp(f,m.leftArm.zRot,-1.07f+cross*.10f);m.rightArm.zRot=lerp(f,m.rightArm.zRot,1.15f+cross*.12f);
  m.leftLeg.xRot=lerp(f,m.leftLeg.xRot,.55f+cross*.13f);m.rightLeg.xRot=lerp(f,m.rightLeg.xRot,.45f-cross*.15f);
  m.leftLeg.zRot=lerp(f,m.leftLeg.zRot,-.25f);m.rightLeg.zRot=lerp(f,m.rightLeg.zRot,.22f);
  m.hat.copyFrom(m.head);m.leftSleeve.copyFrom(m.leftArm);m.rightSleeve.copyFrom(m.rightArm);
  m.leftPants.copyFrom(m.leftLeg);m.rightPants.copyFrom(m.rightLeg);
 }
 private static float lerp(float t,float a,float b){return a+(b-a)*t;}
}
