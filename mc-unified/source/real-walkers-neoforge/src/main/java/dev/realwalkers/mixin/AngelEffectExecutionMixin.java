package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.realwalkers.AngelPlayerRanks;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({MobEffectInstance.class})
abstract class AngelEffectExecutionMixin {
   private static boolean realwalkers$neutral(LivingEntity var0) {
      if (var0 instanceof Player var1 && AngelPlayerRanks.angelForm(var1)) {
         return true;
      }

      return false;
   }

   @WrapOperation(
      method = {"tick"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/effect/MobEffect;applyEffectTick(Lnet/minecraft/world/entity/LivingEntity;I)Z"
      )}
   )
   private boolean realwalkers$skipTick(MobEffect var1, LivingEntity var2, int var3, Operation<Boolean> var4) {
      return realwalkers$neutral(var2) || (Boolean)var4.call(new Object[]{var1, var2, var3});
   }

   @WrapOperation(
      method = {"onEffectStarted"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/effect/MobEffect;onEffectStarted(Lnet/minecraft/world/entity/LivingEntity;I)V"
      )}
   )
   private void realwalkers$skipStart(MobEffect var1, LivingEntity var2, int var3, Operation<Void> var4) {
      if (!realwalkers$neutral(var2)) {
         var4.call(new Object[]{var1, var2, var3});
      }
   }

   @WrapOperation(
      method = {"onEffectAdded"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/effect/MobEffect;onEffectAdded(Lnet/minecraft/world/entity/LivingEntity;I)V"
      )}
   )
   private void realwalkers$skipAdd(MobEffect var1, LivingEntity var2, int var3, Operation<Void> var4) {
      if (!realwalkers$neutral(var2)) {
         var4.call(new Object[]{var1, var2, var3});
      }
   }
}
