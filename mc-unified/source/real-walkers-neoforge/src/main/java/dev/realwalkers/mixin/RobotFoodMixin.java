package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.realwalkers.RobotBody;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Player.class})
abstract class RobotFoodMixin {
   @WrapOperation(
      method = {"tick"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/food/FoodData;tick(Lnet/minecraft/world/entity/player/Player;)V"
      )}
   )
   private void rw$skipRobotFoodTick(FoodData var1, Player var2, Operation<Void> var3) {
      if (!RobotBody.active(var2)) {
         var3.call(new Object[]{var1, var2});
      }
   }

   @Inject(
      method = {"causeFoodExhaustion"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void rw$skipRobotExhaustion(float var1, CallbackInfo var2) {
      if (RobotBody.active((Player)(Object)this)) {
         var2.cancel();
      }
   }

   @Inject(
      method = {"canEat"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void rw$robotCannotEat(boolean var1, CallbackInfoReturnable<Boolean> var2) {
      if (RobotBody.active((Player)(Object)this)) {
         var2.setReturnValue(false);
      }
   }
}
