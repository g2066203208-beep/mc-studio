package dev.realwalkers.mixin;

import dev.realwalkers.territory.TerritoryMonsterBarrier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Clip actual hostile movement before vanilla applies terrain collision. */
@Mixin(Entity.class)
public abstract class TerritoryMonsterMovementMixin {
    @ModifyVariable(method = "move(Lnet/minecraft/world/entity/MoverType;Lnet/minecraft/world/phys/Vec3;)V",
        at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1)
    private Vec3 godone$protectFactionBorder(Vec3 movement) {
        var entity=(Entity)(Object)this;
        return dev.realwalkers.RoadPrayerWard.clip(entity,TerritoryMonsterBarrier.clip(entity,movement));
    }
}
