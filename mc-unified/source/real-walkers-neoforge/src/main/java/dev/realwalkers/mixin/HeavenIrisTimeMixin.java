package dev.realwalkers.mixin;

import angelgate.Gate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
   targets = {"net.irisshaders.iris.uniforms.WorldTimeUniforms"},
   remap = false
)
abstract class HeavenIrisTimeMixin {
   @Inject(
      method = {"getWorldDayTime()I"},
      at = {@At("RETURN")},
      cancellable = true,
      require = 0
   )
   private static void realwalkers$showDusk(CallbackInfoReturnable<Integer> var0) {
      ClientLevel var1 = Minecraft.getInstance().level;
      if (var1 != null && var1.dimension().equals(Gate.HEAVEN)) {
         var0.setReturnValue(12500);
      }
   }
}
