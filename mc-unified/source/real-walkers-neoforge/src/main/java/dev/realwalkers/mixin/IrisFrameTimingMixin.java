package dev.realwalkers.mixin;

import dev.cloudwindow.PortalSwitchTiming;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only measures the first Iris frame after an authoritative staged portal transition. */
@Pseudo
@Mixin(targets="net.irisshaders.iris.pipeline.IrisRenderingPipeline",remap=false)
abstract class IrisFrameTimingMixin {
    @Inject(method="beginLevelRendering",at=@At("HEAD"),require=0)
    private void realwalkers$beginbeginLevelRendering(CallbackInfo callback){
        PortalSwitchTiming.begin(PortalSwitchTiming.Phase.IRIS_BEGIN_LEVEL);
    }

    @Inject(method="beginLevelRendering",at=@At("RETURN"),require=0)
    private void realwalkers$endbeginLevelRendering(CallbackInfo callback){
        PortalSwitchTiming.end(PortalSwitchTiming.Phase.IRIS_BEGIN_LEVEL);
    }

    @Inject(method="renderShadows",at=@At("HEAD"),require=0)
    private void realwalkers$beginrenderShadows(CallbackInfo callback){
        PortalSwitchTiming.begin(PortalSwitchTiming.Phase.IRIS_SHADOWS);
    }

    @Inject(method="renderShadows",at=@At("RETURN"),require=0)
    private void realwalkers$endrenderShadows(CallbackInfo callback){
        PortalSwitchTiming.end(PortalSwitchTiming.Phase.IRIS_SHADOWS);
    }

    @Inject(method="beginTranslucents",at=@At("HEAD"),require=0)
    private void realwalkers$beginbeginTranslucents(CallbackInfo callback){
        PortalSwitchTiming.begin(PortalSwitchTiming.Phase.IRIS_TRANSLUCENT);
    }

    @Inject(method="beginTranslucents",at=@At("RETURN"),require=0)
    private void realwalkers$endbeginTranslucents(CallbackInfo callback){
        PortalSwitchTiming.end(PortalSwitchTiming.Phase.IRIS_TRANSLUCENT);
    }

    @Inject(method="finalizeLevelRendering",at=@At("HEAD"),require=0)
    private void realwalkers$beginfinalizeLevelRendering(CallbackInfo callback){
        PortalSwitchTiming.begin(PortalSwitchTiming.Phase.IRIS_FINAL_LEVEL);
        dev.cloudwindow.PortalDestinationIris.beforeFinalComposite(this);
        dev.cloudwindow.PreviewClient.captureSourceApertureMask();
    }

    @Inject(method="finalizeLevelRendering",at=@At("RETURN"),require=0)
    private void realwalkers$endfinalizeLevelRendering(CallbackInfo callback){
        PortalSwitchTiming.end(PortalSwitchTiming.Phase.IRIS_FINAL_LEVEL);
        if(!Boolean.getBoolean("nativecloud.portalAfterLevelReturnQa"))
            dev.cloudwindow.PreviewClient.afterIrisWorldComposite();
    }

    @Inject(method="finalizeGameRendering",at=@At("HEAD"),require=0)
    private void realwalkers$beginfinalizeGameRendering(CallbackInfo callback){
        PortalSwitchTiming.begin(PortalSwitchTiming.Phase.IRIS_FINAL_GAME);
    }

    @Inject(method="finalizeGameRendering",at=@At("RETURN"),require=0)
    private void realwalkers$endfinalizeGameRendering(CallbackInfo callback){
        PortalSwitchTiming.end(PortalSwitchTiming.Phase.IRIS_FINAL_GAME);
    }

    @Inject(method="finalizeLevelRendering",at=@At(value="INVOKE",
        target="Lnet/irisshaders/iris/pipeline/CompositeRenderer;renderAll()V",shift=At.Shift.BEFORE),require=0)
    private void realwalkers$beforeCompositeRenderer(CallbackInfo callback){
        PortalSwitchTiming.begin(PortalSwitchTiming.Phase.IRIS_COMPOSITE);
    }

    @Inject(method="finalizeLevelRendering",at=@At(value="INVOKE",
        target="Lnet/irisshaders/iris/pipeline/CompositeRenderer;renderAll()V",shift=At.Shift.AFTER),require=0)
    private void realwalkers$afterCompositeRenderer(CallbackInfo callback){
        PortalSwitchTiming.end(PortalSwitchTiming.Phase.IRIS_COMPOSITE);
    }

    @Inject(method="finalizeLevelRendering",at=@At(value="INVOKE",
        target="Lnet/irisshaders/iris/pipeline/FinalPassRenderer;renderFinalPass()V",shift=At.Shift.BEFORE),require=0)
    private void realwalkers$beforeFinalPassRenderer(CallbackInfo callback){
        PortalSwitchTiming.begin(PortalSwitchTiming.Phase.IRIS_FINAL_PASS);
    }

    @Inject(method="finalizeLevelRendering",at=@At(value="INVOKE",
        target="Lnet/irisshaders/iris/pipeline/FinalPassRenderer;renderFinalPass()V",shift=At.Shift.AFTER),require=0)
    private void realwalkers$afterFinalPassRenderer(CallbackInfo callback){
        PortalSwitchTiming.end(PortalSwitchTiming.Phase.IRIS_FINAL_PASS);
    }

    @org.spongepowered.asm.mixin.injection.Redirect(method="beginLevelRendering",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/renderer/LevelRenderer;allChanged()V"),require=0)
    private void realwalkers$onlyRefreshActiveWorld(net.minecraft.client.renderer.LevelRenderer renderer){
        // This secondary terrain pass uses its own compiled meshes, not the active chunk renderer.
        if(!dev.cloudwindow.PortalDestinationIris.inDestinationPass())renderer.allChanged();
    }
}
