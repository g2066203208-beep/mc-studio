package dev.aeroprobe.compat.mixin;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Curios 9.6: inherit loaded player slot definitions, never a player's equipped items. */
@Pseudo
@Mixin(targets="top.theillusivec4.curios.common.data.CuriosEntityManager",remap=false)
public abstract class CuriosNpcSlotInheritance {
    private static final ResourceLocation GODONE_ROAD_NPC=ResourceLocation.fromNamespaceAndPath("godone","road_pedestrian");
    @Shadow(remap=false) public abstract Map<String,?> getEntitySlots(EntityType<?> type);

    @Inject(method="getEntitySlots(Lnet/minecraft/world/entity/EntityType;)Ljava/util/Map;",
        at=@At("RETURN"),cancellable=true,require=0,remap=false)
    private void godone$inheritPlayerSlots(EntityType<?> type,CallbackInfoReturnable<Map<String,?>> result){
        if(!GODONE_ROAD_NPC.equals(BuiltInRegistries.ENTITY_TYPE.getKey(type)))return;
        var player=getEntitySlots(EntityType.PLAYER);
        if(player.isEmpty())return;
        var own=result.getReturnValue();
        if(own==null||own.isEmpty()){result.setReturnValue(player);return;}
        var combined=new LinkedHashMap<String,Object>();
        combined.putAll(player);
        combined.putAll(own);
        result.setReturnValue(Map.copyOf(combined));
    }
}
