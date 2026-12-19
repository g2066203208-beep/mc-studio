package dev.realwalkers.mixin;

import dev.realwalkers.GodoneFilmPreview;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class GodoneFilmCameraMixin {
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Inject(method = "setup", at = @At("TAIL"))
    private void godone$previewCamera(BlockGetter level, Entity player, boolean detached,
            boolean reversed, float partial, CallbackInfo ci) {
        var frame = GodoneFilmPreview.frame((Camera)(Object)this);
        if (frame != null) {
            setPosition(frame.eye());
            setRotation(frame.yaw(), frame.pitch());
        }
    }
}
