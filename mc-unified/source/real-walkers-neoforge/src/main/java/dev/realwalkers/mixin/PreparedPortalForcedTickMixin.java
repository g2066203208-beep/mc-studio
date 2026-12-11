package dev.realwalkers.mixin;

import dev.cloudwindow.SceneClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen.Reason;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Minecraft.class})
abstract class PreparedPortalForcedTickMixin {
   @Unique
   private ClientLevel realwalkers$preparedTransition;

   @Shadow
   private void runTick(boolean var1) {
      throw new AssertionError();
   }

   @Inject(
      method = {"setLevel"},
      at = {@At("HEAD")},
      require = 0
   )
   private void realwalkers$beforeSetLevel(ClientLevel var1, Reason var2, CallbackInfo var3) {
      Minecraft var4 = (Minecraft)(Object)this;
      this.realwalkers$preparedTransition = SceneClient.hasPreparedPortalDestination(var4, var1) ? var1 : null;
   }

   @Inject(
      method = {"setLevel"},
      at = {@At("RETURN")},
      require = 0
   )
   private void realwalkers$afterSetLevel(ClientLevel var1, Reason var2, CallbackInfo var3) {
      this.realwalkers$preparedTransition = null;
   }

   @Redirect(
      method = {"updateScreenAndTick"},
      at = @At(
         value = "INVOKE",
         target = "Lnet/minecraft/client/Minecraft;runTick(Z)V"
      ),
      require = 0
   )
   private void realwalkers$avoidPrematureFrame(Minecraft var1, boolean var2, Screen var3) {
      ClientLevel var4 = this.realwalkers$preparedTransition;
      this.realwalkers$preparedTransition = null;
      if (!var2 && var4 != null && var3 instanceof ReceivingLevelScreen && SceneClient.hasPreparedPortalDestination(var1, var4)) {
         SceneClient.logDeferredPortalScreen(var4);
      } else {
         this.runTick(var2);
      }
   }
}
