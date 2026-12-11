package dev.realwalkers.mixin;

import dev.cloudwindow.PortalDestinationIris;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
abstract class PortalDestinationCameraMixin {
    @Inject(method="getMainCamera",at=@At("HEAD"),cancellable=true)
    private void realwalkers$useDestinationCamera(CallbackInfoReturnable<Camera> result){
        if(!Boolean.getBoolean("nativecloud.portalDestinationIrisQa"))return;
        var camera=PortalDestinationIris.cameraOverride();
        if(camera!=null)result.setReturnValue(camera);
    }
}
