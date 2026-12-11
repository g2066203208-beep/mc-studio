package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.realwalkers.AngelPlayerRanks;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gameevent.GameEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({LivingEntity.class})
abstract class AngelElytraKeepMixin {
   @WrapOperation(
      method = {"updateFallFlying"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/item/ItemStack;canElytraFly(Lnet/minecraft/world/entity/LivingEntity;)Z"
      )}
   )
   private boolean rw$allowInnateGlide(ItemStack var1, LivingEntity var2, Operation<Boolean> var3) {
      return AngelPlayerRanks.innateElytra(var2) || (Boolean)var3.call(new Object[]{var1, var2});
   }

   @WrapOperation(
      method = {"updateFallFlying"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/item/ItemStack;elytraFlightTick(Lnet/minecraft/world/entity/LivingEntity;I)Z"
      )}
   )
   private boolean rw$maintainInnateGlide(ItemStack var1, LivingEntity var2, int var3, Operation<Boolean> var4) {
      if (!AngelPlayerRanks.innateElytra(var2)) {
         return (Boolean)var4.call(new Object[]{var1, var2, var3});
      } else {
         if (!var2.level().isClientSide && (var3 + 1) % 10 == 0) {
            var2.gameEvent(GameEvent.ELYTRA_GLIDE);
         }

         return true;
      }
   }
}
