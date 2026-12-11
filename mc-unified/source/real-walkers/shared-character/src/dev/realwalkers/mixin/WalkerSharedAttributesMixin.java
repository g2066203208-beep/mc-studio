package dev.realwalkers.mixin;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Add player-registered attribute types to real Walkers, never to a synthetic player. */
@Mixin(DefaultAttributes.class)
abstract class WalkerSharedAttributesMixin {
    @Unique private static volatile AttributeSupplier[] realwalkers$cached;

    @Inject(method="getSupplier",at=@At("RETURN"),cancellable=true,require=1)
    private static void realwalkers$sharePlayerSchema(EntityType<? extends LivingEntity> type,
        CallbackInfoReturnable<AttributeSupplier> result){
        // Do not resolve a deferred NPC type while vanilla is building unrelated suppliers.
        var key=BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if(key==null || !key.getNamespace().equals("realwalkers") || !key.getPath().equals("walker"))return;
        var npc=result.getReturnValue();
        var player=DefaultAttributes.getSupplier(EntityType.PLAYER);
        if(npc==null||player==null)return;
        var cached=realwalkers$cached;
        if(cached!=null&&cached[0]==npc&&cached[1]==player){result.setReturnValue(cached[2]);return;}
        // The suppliers are already finalized by NeoForge. Late mod registration order
        // does not affect this merge. Keep authored NPC defaults and all entity-local state.
        var merged=new AttributeSupplier.Builder(npc);
        BuiltInRegistries.ATTRIBUTE.holders().filter(a->player.hasAttribute(a)&&!npc.hasAttribute(a))
            .forEach(a->merged.add(a,player.getBaseValue(a)));
        var resolved=merged.build();
        realwalkers$cached=new AttributeSupplier[]{npc,player,resolved};
        result.setReturnValue(resolved);
    }

}
