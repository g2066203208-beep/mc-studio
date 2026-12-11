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

@Pseudo
@Mixin(targets="net.irisshaders.iris.pipeline.PipelineManager",remap=false,priority=900)
abstract class IrisPortalReuseMixin {
    @Shadow @Final private Map<Object,Object> pipelinesPerDimension;
    @Inject(method="destroyPipeline()V",at=@At("HEAD"),cancellable=true,require=0)
    private void realwalkers$keepExactPortalPrograms(CallbackInfo callback){
        if(PortalIrisReuse.movePipeline(this,pipelinesPerDimension))callback.cancel();
    }
}
