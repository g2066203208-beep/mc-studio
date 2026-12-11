package dev.realwalkers.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.cloudwindow.PortalDestinationIris;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class PortalDestinationTargetMixin {
    @Inject(method="getMainRenderTarget",at=@At("HEAD"),cancellable=true)
    private void realwalkers$useDestinationTarget(CallbackInfoReturnable<RenderTarget> result){
        if(!Boolean.getBoolean("nativecloud.portalDestinationIrisQa"))return;
        var target=PortalDestinationIris.targetOverride();
        if(target!=null)result.setReturnValue(target);
    }
}
