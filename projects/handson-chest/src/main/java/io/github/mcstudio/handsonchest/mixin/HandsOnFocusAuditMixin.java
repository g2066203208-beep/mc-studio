package io.github.mcstudio.handsonchest.mixin;

import com.pockyl.diegesis.impl.client.ClientStation;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Actual focus lifecycle, not scene preload: used by black-box X11 tests. */
@Mixin(value=ClientStation.class,remap=false)
abstract class HandsOnFocusAuditMixin {
    @Inject(method="setFocusedInternal",at=@At("TAIL"),remap=false)
    private void mcstudio$focus(boolean value,CallbackInfo ci) {
        if (!"compat".equals(System.getenv("CHEST_TEST_SUITE"))) return;
        ClientStation station=(ClientStation)(Object)this;
        LoggerFactory.getLogger("MCStudio/HandsOnAudit").info("MCSTUDIO_FOCUS {} {}",station.type().id(),value);
    }
}
