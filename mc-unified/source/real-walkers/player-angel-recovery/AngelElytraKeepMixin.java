package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.realwalkers.AngelPlayerRanks;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class AngelElytraKeepMixin {
    @WrapOperation(method="updateFallFlying", at=@At(value="INVOKE",
        target="Lnet/minecraft/world/item/ItemStack;canElytraFly(Lnet/minecraft/world/entity/LivingEntity;)Z"))
    private boolean rw$allowInnateGlide(ItemStack stack,LivingEntity entity,Operation<Boolean> original){
        return AngelPlayerRanks.innateElytra(entity) || original.call(stack,entity);
    }

    @WrapOperation(method="updateFallFlying", at=@At(value="INVOKE",
        target="Lnet/minecraft/world/item/ItemStack;elytraFlightTick(Lnet/minecraft/world/entity/LivingEntity;I)Z"))
    private boolean rw$maintainInnateGlide(ItemStack stack,LivingEntity entity,int ticks,Operation<Boolean> original){
        if(!AngelPlayerRanks.innateElytra(entity))return original.call(stack,entity,ticks);
        if(!entity.level().isClientSide && (ticks+1)%10==0)
            entity.gameEvent(net.minecraft.world.level.gameevent.GameEvent.ELYTRA_GLIDE);
        return true;
    }
}
