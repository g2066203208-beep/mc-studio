package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.realwalkers.AngelPlayerRanks;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({LivingEntity.class})
abstract class AngelEffectAttributeMixin {
   @WrapOperation(
      method = {"onEffectAdded", "onEffectUpdated"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/world/effect/MobEffect;addAttributeModifiers(Lnet/minecraft/world/entity/ai/attributes/AttributeMap;I)V"
      )}
   )
   private void realwalkers$attributeEffects(MobEffect var1, AttributeMap var2, int var3, Operation<Void> var4) {
      if (!((Object)this instanceof Player var5) || !AngelPlayerRanks.angelForm(var5)) {
         var4.call(new Object[]{var1, var2, var3});
      }
   }
}
