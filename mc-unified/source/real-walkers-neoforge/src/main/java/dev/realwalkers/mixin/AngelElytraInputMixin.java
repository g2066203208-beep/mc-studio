package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.realwalkers.AngelPlayerRanks;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({LocalPlayer.class})
abstract class AngelElytraInputMixin {
   @WrapOperation(
      method = {"aiStep"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/item/ItemStack;canElytraFly(Lnet/minecraft/world/entity/LivingEntity;)Z"
      )}
   )
   private boolean rw$allowInnateGlide(ItemStack var1, LivingEntity var2, Operation<Boolean> var3) {
      return AngelPlayerRanks.innateElytra(var2) || (Boolean)var3.call(new Object[]{var1, var2});
   }
}
