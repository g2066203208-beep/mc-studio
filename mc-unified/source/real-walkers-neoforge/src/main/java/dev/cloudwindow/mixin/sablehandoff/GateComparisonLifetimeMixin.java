package dev.cloudwindow.mixin.sablehandoff;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
/** QA only: keep the physical aperture open long enough for a fixed-camera A/B capture. */
@Mixin(targets="angelgate.Gate", remap=false)
abstract class GateComparisonLifetimeMixin {
    @ModifyConstant(method="opened", constant=@Constant(longValue=230L), require=1)
    private static long realwalkers$holdComparisonWindow(long normalLifetime) {
        if(!Boolean.getBoolean("nativecloud.portalComparisonLongGate"))return normalLifetime;
        return Boolean.getBoolean("nativecloud.sableSeamParkQa")?2400L:1200L;
    }
}
