package dev.realwalkers.aquaticorchestra.client;

import dev.realwalkers.aquaticorchestra.SaxKeyBindings;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class SaxKeyboardMixin {
    @Inject(method="keyPress(JIIII)V",at=@At("HEAD"),cancellable=true)
    private void aquaticorchestra$saxFingerInput(long window,int key,int scancode,int action,int mods,CallbackInfo callback){
        if(SaxKeyBindings.handle(window,key,scancode,action))callback.cancel();
    }
}
