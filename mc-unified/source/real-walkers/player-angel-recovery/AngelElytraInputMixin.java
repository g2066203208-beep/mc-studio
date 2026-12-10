package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.realwalkers.AngelPlayerRanks;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LocalPlayer.class)
abstract class AngelElytraInputMixin {
    @WrapOperation(method="aiStep", at=@At(value="INVOKE",
        target="Lnet/minecraft/world/item/ItemStack;canElytraFly(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean rw$allowInnateGlide(ItemStack stack,LivingEntity entity,Operation<Boolean> original){
        return AngelPlayerRanks.innateElytra(entity) || original.call(stack,entity);
    }
}
