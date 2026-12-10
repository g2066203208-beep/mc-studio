package dev.realwalkers.mixin;

import dev.realwalkers.AngelPlayerRanks;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MobEffectInstance.class)
abstract class AngelEffectExecutionMixin {
    private static boolean realwalkers$neutral(LivingEntity e){
        return e instanceof Player p && AngelPlayerRanks.angelForm(p);
    }
    @WrapOperation(method="tick",at=@At(value="INVOKE",target="Lnet/minecraft/world/effect/MobEffect;applyEffectTick(Lnet/minecraft/world/entity/LivingEntity;I)Z"))
    private boolean realwalkers$skipTick(MobEffect effect,LivingEntity living,int amplifier,Operation<Boolean> call){
        return realwalkers$neutral(living)||call.call(effect,living,amplifier);
    }
    @WrapOperation(method="onEffectStarted",at=@At(value="INVOKE",target="Lnet/minecraft/world/effect/MobEffect;onEffectStarted(Lnet/minecraft/world/entity/LivingEntity;I)V"))
    private void realwalkers$skipStart(MobEffect effect,LivingEntity living,int amplifier,Operation<Void> call){
        if(!realwalkers$neutral(living))call.call(effect,living,amplifier);
    }
    @WrapOperation(method="onEffectAdded",at=@At(value="INVOKE",target="Lnet/minecraft/world/effect/MobEffect;onEffectAdded(Lnet/minecraft/world/entity/LivingEntity;I)V"))
    private void realwalkers$skipAdd(MobEffect effect,LivingEntity living,int amplifier,Operation<Void> call){
        if(!realwalkers$neutral(living))call.call(effect,living,amplifier);
    }
}
