package dev.realwalkers.mixin;

import dev.realwalkers.AngelHaloLight;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Raise the existing Iris lighting scalar; held items, item IDs and the world stay unchanged. */
@Pseudo
@Mixin(targets="net.irisshaders.iris.uniforms.IdMapUniforms$HeldItemSupplier",remap=false)
abstract class AngelIrisHandLightMixin {
    @Shadow @Final private InteractionHand hand;

    @Inject(method="getLightValue()I",at=@At("RETURN"),cancellable=true,require=0)
    private void realwalkers$angelLight(CallbackInfoReturnable<Integer> result){
        if(hand==InteractionHand.MAIN_HAND&&AngelHaloLight.localTorchFallback())
            result.setReturnValue(Math.max(14,result.getReturnValueI()));
    }
}
