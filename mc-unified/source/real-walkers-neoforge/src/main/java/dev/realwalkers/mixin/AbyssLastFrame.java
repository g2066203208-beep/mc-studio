package dev.realwalkers.mixin;

import dev.realwalkers.AbyssVeilClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class AbyssLastFrame {
 @Inject(method="render",at=@At(value="INVOKE",target="Lnet/minecraft/client/gui/GuiGraphics;flush()V",shift=At.Shift.AFTER),require=1)
 private void godone$veilAfterAllHud(DeltaTracker ticks,boolean renderLevel,CallbackInfo ci){
  AbyssVeilClient.renderFinal();
 }
}
