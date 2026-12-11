package dev.realwalkers.mixin;

import dev.cloudwindow.PortalSwitchTiming;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An opt-in observer of the installed Iris pipeline lifecycle. No dependency or replacement. */
@Pseudo
@Mixin(targets="net.irisshaders.iris.pipeline.PipelineManager",remap=false)
abstract class IrisPortalTimingMixin {
    @Inject(method="destroyPipeline()V",at=@At("HEAD"),require=0)
    private void realwalkers$beforeDestroy(CallbackInfo callback){
        PortalSwitchTiming.begin(PortalSwitchTiming.Phase.IRIS_DESTROY);
    }
    @Inject(method="destroyPipeline()V",at=@At("RETURN"),require=0)
    private void realwalkers$afterDestroy(CallbackInfo callback){
        PortalSwitchTiming.end(PortalSwitchTiming.Phase.IRIS_DESTROY);
    }
    @Inject(method="preparePipeline",at=@At("HEAD"),cancellable=true,require=0)
    private void realwalkers$beforePrepare(CallbackInfoReturnable<Object> callback){
        var pipeline=dev.cloudwindow.PortalDestinationIris.pipelineOverride();
        if(pipeline!=null){
            callback.setReturnValue(pipeline);
            return;
        }
        PortalSwitchTiming.begin(PortalSwitchTiming.Phase.IRIS_PREPARE);
    }
    @Inject(method="preparePipeline",at=@At("RETURN"),require=0)
    private void realwalkers$afterPrepare(CallbackInfoReturnable<?> callback){
        PortalSwitchTiming.end(PortalSwitchTiming.Phase.IRIS_PREPARE);
    }

    @Inject(method="getPipelineNullable",at=@At("HEAD"),cancellable=true,require=0)
    private void realwalkers$useDestinationPipelineNullable(CallbackInfoReturnable<Object> result){
        var pipeline=dev.cloudwindow.PortalDestinationIris.pipelineOverride();
        if(pipeline!=null)result.setReturnValue(pipeline);
    }
    @Inject(method="getPipeline",at=@At("HEAD"),cancellable=true,require=0)
    private void realwalkers$useDestinationPipeline(CallbackInfoReturnable<java.util.Optional<?>> result){
        var pipeline=dev.cloudwindow.PortalDestinationIris.pipelineOverride();
        if(pipeline!=null)result.setReturnValue(java.util.Optional.of(pipeline));
    }
}
