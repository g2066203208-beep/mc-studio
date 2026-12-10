package rcmotion.mixin;
import java.util.UUID;
import rcmotion.Context;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="strm.emfcompat.core.EMFCompatCore",remap=false)
abstract class CompatGate {
 @Inject(method="isLocalPlayerInFirstPerson",at=@At("RETURN"),cancellable=true)
 private static void rcmotion_allowBodyMotion(UUID requested,CallbackInfoReturnable<Boolean> result) {
  var draw=Context.DRAW.get();
  if(draw!=null && draw.player().equals(requested) && result.getReturnValue())result.setReturnValue(false);
 }
}
