package rcmotion.mixin;
import rcmotion.Context;
import net.minecraft.client.player.AbstractClientPlayer;
import strm.emfcompat.core.ik.IKFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets="strm.touchnmotion.interaction.InteractionRuntime",remap=false)
abstract class CaptureTiming {
 @Inject(method="modelPose",at=@At("HEAD"),cancellable=true)
 private static void rcmotion_skipHiddenInteraction(AbstractClientPlayer player,IKFrame frame,CallbackInfo ci){
  var captured=Context.CAPTURE.get();
  if(captured!=null && captured.equals(player.getUUID()))ci.cancel();
 }
}
