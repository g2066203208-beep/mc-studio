package dev.realwalkers.mixin;

import dev.cloudwindow.PortalDestinationIris;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep the exact installed IrisVeil bridge cache separate for the portal pipeline.
 * Ordinary views still use the upstream cache generation and resource reloads. */
@Pseudo
@Mixin(targets="top.leonx.irisveil.compat.veil.IrisVeilShaderCache",remap=false)
abstract class PortalDestinationVeilFingerprintMixin {
    @Inject(method="shaderPackFingerprint",at=@At("HEAD"),cancellable=true,require=0)
    private static void realwalkers$usePortalFingerprint(CallbackInfoReturnable<String> result){
        if(!Boolean.getBoolean("nativecloud.portalDestinationIrisQa"))return;
        var key=PortalDestinationIris.veilFingerprint();
        if(key!=null)result.setReturnValue(key);
    }
}
