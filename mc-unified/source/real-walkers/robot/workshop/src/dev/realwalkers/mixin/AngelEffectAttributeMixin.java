package dev.realwalkers.mixin;

import dev.realwalkers.AngelPlayerRanks;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.player.Player;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
abstract class AngelEffectAttributeMixin {
    @WrapOperation(method={"onEffectAdded","onEffectUpdated"},at=@At(value="INVOKE",target="Lnet/minecraft/world/effect/MobEffect;addAttributeModifiers(Lnet/minecraft/world/entity/ai/attributes/AttributeMap;I)V"))
    private void realwalkers$attributeEffects(MobEffect effect,AttributeMap attrs,int amplifier,Operation<Void> call){
        if(!((Object)this instanceof Player p && AngelPlayerRanks.angelForm(p)))call.call(effect,attrs,amplifier);
    }
}
