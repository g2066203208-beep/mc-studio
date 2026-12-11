package dev.realwalkers.mixin;

import dev.realwalkers.RobotBody;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({LivingEntity.class})
abstract class RobotEmptyTargetMixin {
   @Inject(
      method = {"isPickable", "isPushable"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private void realwalkers$ignoreEmpty(CallbackInfoReturnable<Boolean> var1) {
      if (RobotBody.empty((LivingEntity)(Object)this)) {
         var1.setReturnValue(false);
      }
   }
}
