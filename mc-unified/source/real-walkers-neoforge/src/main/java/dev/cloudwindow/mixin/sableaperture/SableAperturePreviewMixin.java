package dev.cloudwindow.mixin.sableaperture;
import dev.cloudwindow.SableApertureRenderStaging;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="dev.cloudwindow.PreviewClient",remap=false)
abstract class SableAperturePreviewMixin {
    @Inject(method="drawRealAperture",at=@At("HEAD"),require=1)
    private static void shipPortal$beforeStencil(RenderLevelStageEvent event,Minecraft mc,@Coerce Object scene,
            @Coerce Object opening,@Coerce Object camera,@Coerce Object base,@Coerce Object preview,
            CallbackInfoReturnable<Boolean> ci){
        SableApertureRenderStaging.beforeMask(event,scene,preview);
    }
}
