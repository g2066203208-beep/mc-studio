package dev.reme.livingskin.mixin;
import dev.reme.livingskin.LocalSkinRuntime;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(AbstractClientPlayer.class)
abstract class PlayerSkinMixin {
    @Inject(method="getSkin",at=@At("RETURN"),cancellable=true)
    private void reme$animateSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        cir.setReturnValue(LocalSkinRuntime.replace((AbstractClientPlayer)(Object)this,cir.getReturnValue()));
    }
}
