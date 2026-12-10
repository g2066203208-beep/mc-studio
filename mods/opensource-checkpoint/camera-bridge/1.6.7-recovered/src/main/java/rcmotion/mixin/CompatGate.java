package rcmotion.mixin;

import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rcmotion.Context;

@Mixin(
   targets = {"strm.emfcompat.core.EMFCompatCore"},
   remap = false
)
abstract class CompatGate {
   @Inject(
      method = {"isLocalPlayerInFirstPerson"},
      at = {@At("RETURN")},
      cancellable = true
   )
   private static void rcmotion_allowBodyMotion(UUID var0, CallbackInfoReturnable<Boolean> var1) {
      Context.NativeDraw var2 = Context.DRAW.get();
      if (var2 != null && var2.player().equals(var0) && (Boolean)var1.getReturnValue()) {
         var1.setReturnValue(false);
      }
   }
}
