package dev.realwalkers.mixin;

import dev.realwalkers.HandholdingPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class HandsHumanoidModelMixin {
    @Inject(method="setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",at=@At("TAIL"),require=1)
    private void godone$reachForCompanion(LivingEntity entity,float swing,float amount,float age,float yaw,float pitch,CallbackInfo ci) {
        HandholdingPose.arms((HumanoidModel<?>)(Object)this,entity);
    }
}
