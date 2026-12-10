package dev.realwalkers.mixin;

import angelgate.PortalBridge;
import dev.cloudwindow.HeavenAperturePriority;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Observe the authoritative open/close scope. Does not grant permission or move entities. */
@Mixin(targets="dev.cloudwindow.NativeCloud",remap=false)
abstract class NativeCloudAperturePriorityMixin {
    @Inject(method="open",at=@At("RETURN"),cancellable=true,require=1)
    private static void realwalkers$registerPhysicalReturn(PortalBridge.Aperture aperture,CallbackInfoReturnable<Runnable> callback){
        var original=callback.getReturnValue();
        var scoped=HeavenAperturePriority.wrap(aperture,original);
        if(scoped!=original)callback.setReturnValue(scoped);
    }
}
