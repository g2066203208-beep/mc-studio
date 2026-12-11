package dev.realwalkers.mixin;

import dev.realwalkers.RobotBody;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Entity.class})
abstract class RobotBlockCollisionMixin {
   @Inject(
      method = {"isNoGravity"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0
   )
   private void realwalkers$noFallWhenEmpty(CallbackInfoReturnable<Boolean> var1) {
      if (RobotBody.empty((Entity)(Object)this)) {
         var1.setReturnValue(true);
      }
   }

   @Inject(
      method = {"collide"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void realwalkers$collide(Vec3 var1, CallbackInfoReturnable<Vec3> var2) {
      Vec3 var3 = RobotBody.move((Entity)(Object)this, var1);
      if (var3 != null) {
         var2.setReturnValue(var3);
      }
   }
}
