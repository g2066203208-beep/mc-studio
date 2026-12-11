package dev.realwalkers.mixin;

import dev.cloudwindow.PortalDestinationIris;
import dev.cloudwindow.PortalGameRendererAccess;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
abstract class PortalDestinationCameraMixin implements PortalGameRendererAccess {
    @Shadow @Final @Mutable private Camera mainCamera;
    @Shadow @Final @Mutable private LightTexture lightTexture;
    @Shadow private boolean renderHand;

    @Override public Camera realwalkers$portalCameraField(){return mainCamera;}
    @Override public LightTexture realwalkers$portalLightField(){return lightTexture;}
    @Override public boolean realwalkers$portalHandFlag(){return renderHand;}
    @Override public void realwalkers$bindPortalRenderFields(Camera camera,LightTexture light,boolean hand){
        mainCamera=camera;
        lightTexture=light;
        renderHand=hand;
    }

    @Inject(method="pick",at=@At("HEAD"),cancellable=true,require=0)
    private void realwalkers$noPortalInteraction(float delta,CallbackInfo callback){
        if(PortalDestinationIris.inDestinationPass())callback.cancel();
    }
    @Inject(method="getMainCamera",at=@At("HEAD"),cancellable=true)
    private void realwalkers$useDestinationCamera(CallbackInfoReturnable<Camera> result){
        if(!Boolean.getBoolean("nativecloud.portalDestinationIrisQa"))return;
        var camera=PortalDestinationIris.cameraOverride();
        if(camera!=null)result.setReturnValue(camera);
    }

    @ModifyVariable(method="resetProjectionMatrix",at=@At("HEAD"),argsOnly=true,require=0)
    private Matrix4f realwalkers$clipTargetProjectionState(Matrix4f projection){
        return PortalDestinationIris.pairedProjection(projection);
    }
    @ModifyArg(method="renderLevel",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"),
        index=6,require=0)
    private Matrix4f realwalkers$clipTargetWorldDraw(Matrix4f projection){
        return PortalDestinationIris.pairedProjection(projection);
    }

    @Inject(method="renderLevel",at=@At(value="INVOKE",
        target="Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",
        shift=At.Shift.AFTER),require=0)
    private void realwalkers$afterSourceWorldReturned(net.minecraft.client.DeltaTracker frame,CallbackInfo callback){
        if(Boolean.getBoolean("nativecloud.portalAfterLevelReturnQa"))
            dev.cloudwindow.PreviewClient.afterIrisWorldComposite();
    }
}
