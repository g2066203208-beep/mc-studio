package dev.realwalkers.mixin;

import dev.cloudwindow.PortalNativeHullDrawProbe;
import dev.ryanhcode.sable.sublevel.render.fancy.FancySubLevelRenderData;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="dev.ryanhcode.sable.sublevel.render.fancy.FancySubLevelCommandBuilder",remap=false)
abstract class PortalFancyHullDrawProbeMixin {
    @Unique private int realwalkers$submittedCommands;
    @Inject(method="draw",at=@At("HEAD"),require=0)
    private void realwalkers$begin(FancySubLevelRenderData data,RenderType layer,int x,int y,int z,CallbackInfo ci){
        realwalkers$submittedCommands=0;
    }
    @Inject(method="draw",at=@At(value="INVOKE",target="Ldev/ryanhcode/sable/sublevel/render/staging/StagingBuffer;reserve(J)J"),require=0)
    private void realwalkers$actualBuffer(FancySubLevelRenderData data,RenderType layer,int x,int y,int z,CallbackInfo ci){
        realwalkers$submittedCommands++;
    }
    @Inject(method="draw",at=@At("RETURN"),require=0)
    private void realwalkers$end(FancySubLevelRenderData data,RenderType layer,int x,int y,int z,CallbackInfo ci){
        PortalNativeHullDrawProbe.nativeSubmitted(data.getSubLevel(),layer,realwalkers$submittedCommands);
    }
}
