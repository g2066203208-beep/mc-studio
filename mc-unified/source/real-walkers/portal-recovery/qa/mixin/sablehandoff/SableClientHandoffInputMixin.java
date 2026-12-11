package dev.cloudwindow.mixin.sablehandoff;

import dev.cloudwindow.SableClientHandoffQa;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=LocalPlayer.class,priority=1600)
abstract class SableClientHandoffInputMixin {
    @Inject(method="sendPosition",at=@At("HEAD"),cancellable=true,require=1)
    private void realwalkers$waitForNativeDestinationDeck(CallbackInfo ci){
        if(SableClientHandoffQa.waitBeforeSend((LocalPlayer)(Object)this))ci.cancel();
    }
}
