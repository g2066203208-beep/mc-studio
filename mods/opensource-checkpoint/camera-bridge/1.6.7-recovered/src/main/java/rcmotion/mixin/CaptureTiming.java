package rcmotion.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.UUID;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rcmotion.Context;
import strm.emfcompat.core.ik.IKFrame;
import strm.touchnmotion.interaction.EntityStates.Entry;

@Mixin(
   targets = {"strm.touchnmotion.interaction.InteractionRuntime", "strm.touchnmotion.footgrounding.compat.FootGrounding"},
   remap = false
)
abstract class CaptureTiming {
   @Inject(
      method = {"modelPose(Lnet/minecraft/client/player/AbstractClientPlayer;Lstrm/emfcompat/core/ik/IKFrame;)V"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private static void rcmotion_skipHiddenInteraction(AbstractClientPlayer var0, IKFrame var1, CallbackInfo var2) {
      UUID var3 = Context.CAPTURE.get();
      if (var3 != null && var3.equals(var0.getUUID())) {
         var2.cancel();
      }
   }

   @WrapOperation(
      method = {"modelPose(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lstrm/touchnmotion/interaction/EntityStates;due(Lstrm/touchnmotion/interaction/EntityStates$Entry;J)D"
      )},
      require = 0
   )
   private static double rcmotion_keepCachedFeet(Entry<?> var0, long var1, Operation<Double> var3, AbstractClientPlayer var4, PoseStack var5) {
      UUID var6 = Context.CAPTURE.get();
      return var6 != null && var6.equals(var4.getUUID()) ? -1.0 : (Double)var3.call(new Object[]{var0, var1});
   }
}
