package dev.reme.livingskin.mixin;
import com.mojang.blaze3d.platform.NativeImage;
import dev.reme.livingskin.AutoSkinRuntime;
import net.minecraft.client.renderer.texture.HttpTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(HttpTexture.class)
abstract class HttpSkinMixin {
    @Shadow @Final private boolean processLegacySkin;
    @Inject(method="upload",at=@At("HEAD"))
    private void reme$captureSkin(NativeImage image,CallbackInfo ci){
        if(processLegacySkin)AutoSkinRuntime.capture((HttpTexture)(Object)this,image);
    }
}
