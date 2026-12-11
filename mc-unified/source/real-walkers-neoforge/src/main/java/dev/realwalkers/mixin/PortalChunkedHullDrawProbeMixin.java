package dev.realwalkers.mixin;

import dev.cloudwindow.PortalNativeHullDrawProbe;
import dev.ryanhcode.sable.sublevel.render.vanilla.VanillaChunkedSubLevelRenderData;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sodium ReachAround uses this native Sable draw, not the separate Fancy backend. */
@Pseudo
@Mixin(targets="dev.ryanhcode.sable.sublevel.render.vanilla.VanillaChunkedSubLevelRenderData",remap=false)
abstract class PortalChunkedHullDrawProbeMixin {
    @Unique private int realwalkers$submittedDraws;
    @Inject(method="renderChunkedSubLevel",at=@At("HEAD"),require=0)
    private void realwalkers$begin(RenderType layer,ShaderInstance shader,Matrix4f matrix,double x,double y,double z,CallbackInfo ci){
        realwalkers$submittedDraws=0;
    }
    @Inject(method="renderChunkedSubLevel",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/vertex/VertexBuffer;draw()V",shift=At.Shift.AFTER),require=0)
    private void realwalkers$actualDraw(RenderType layer,ShaderInstance shader,Matrix4f matrix,double x,double y,double z,CallbackInfo ci){
        realwalkers$submittedDraws++;
    }
    @Inject(method="renderChunkedSubLevel",at=@At("RETURN"),require=0)
    private void realwalkers$end(RenderType layer,ShaderInstance shader,Matrix4f matrix,double x,double y,double z,CallbackInfo ci){
        PortalNativeHullDrawProbe.nativeSubmitted(((VanillaChunkedSubLevelRenderData)(Object)this).getSubLevel(),layer,realwalkers$submittedDraws);
    }
}
