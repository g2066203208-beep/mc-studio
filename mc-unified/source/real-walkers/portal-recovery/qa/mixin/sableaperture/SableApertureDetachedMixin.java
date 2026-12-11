package dev.cloudwindow.mixin.sableaperture;
import dev.cloudwindow.SableApertureRenderStaging;

import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets="dev.cloudwindow.DetachedDestination",remap=false)
abstract class SableApertureDetachedMixin {
    // This ABI is called exclusively by PreviewClient.drawRealAperture in the audited candidate.
    // Also verify the exact aperture stencil and managed claim in case other callers are added.
    @Inject(method="draw",at=@At("RETURN"),require=1)
    private void shipPortal$insideStencil(RenderLevelStageEvent event,double dx,double dy,double dz,CallbackInfo ci){
        SableApertureRenderStaging.insideMask(event,this,dx,dy,dz);
    }
}
