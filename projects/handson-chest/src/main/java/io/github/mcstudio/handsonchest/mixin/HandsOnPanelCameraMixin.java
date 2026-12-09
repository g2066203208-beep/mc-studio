package io.github.mcstudio.handsonchest.mixin;

import com.pockyl.diegesis.impl.client.focus.FocusController;
import io.github.mcstudio.handsonchest.client.InventoryPlacement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only widens the current station framing when the placement solver cannot find clear space. */
@Mixin(value=FocusController.class,remap=false)
abstract class HandsOnPanelCameraMixin {
    @Inject(method="fov",at=@At("RETURN"),cancellable=true,remap=false)
    private void mcstudio$fit(double original,CallbackInfoReturnable<Double> cir){
        FocusController controller=(FocusController)(Object)this;
        cir.setReturnValue(InventoryPlacement.fov(controller.station(),cir.getReturnValueD(),controller.arrival()));
    }
}
