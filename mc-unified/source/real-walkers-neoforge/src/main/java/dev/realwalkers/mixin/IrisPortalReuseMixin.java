package dev.realwalkers.mixin;

import dev.cloudwindow.PortalIrisReuse;
import java.util.Map;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.irisshaders.iris.shaderpack.materialmap.NamespacedId;

@Pseudo
@Mixin(targets="net.irisshaders.iris.pipeline.PipelineManager",remap=false,priority=900)
abstract class IrisPortalReuseMixin {
    @Shadow @Final private Map<Object,Object> pipelinesPerDimension;
    @Inject(method="preparePipeline",at=@At("HEAD"),require=0)
    private void realwalkers$installWarmTarget(NamespacedId key,CallbackInfoReturnable<?> callback){
        if(pipelinesPerDimension.containsKey(key))return;
        var pipeline=dev.cloudwindow.PortalDestinationIris.takeWarmPipeline(key);
        if(pipeline!=null)pipelinesPerDimension.put(key,pipeline);
    }

    @Inject(method="destroyPipeline()V",at=@At("HEAD"),cancellable=true,require=0)
    private void realwalkers$keepExactPortalPrograms(CallbackInfo callback){
        dev.cloudwindow.PortalDestinationIris.parkOutgoingPipeline(this,pipelinesPerDimension);
        if(PortalIrisReuse.movePipeline(this,pipelinesPerDimension))callback.cancel();
    }
}
