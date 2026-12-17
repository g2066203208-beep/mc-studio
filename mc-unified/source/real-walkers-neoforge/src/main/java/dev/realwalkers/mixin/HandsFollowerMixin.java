package dev.realwalkers.mixin;

import dev.realwalkers.Handholding;
import dev.realwalkers.Walker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=Walker.class,remap=false)
abstract class HandsFollowerMixin {
    @Inject(method="customServerAiStep",at=@At("HEAD"),cancellable=true,require=1)
    private void godone$yieldToHandsFollower(CallbackInfo ci) {
        if(dev.realwalkers.AngelOriginTutorial.ownsGuide((Walker)(Object)this)||dev.realwalkers.FarmOriginTutorial.guides((Walker)(Object)this)||dev.realwalkers.CivicOriginTutorial.guides((Walker)(Object)this)||Handholding.ownsFollowerMotion((Walker)(Object)this))ci.cancel();
    }
}
