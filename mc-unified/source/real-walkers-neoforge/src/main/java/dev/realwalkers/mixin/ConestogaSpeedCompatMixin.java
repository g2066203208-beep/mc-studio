package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.realwalkers.transport.WagonSpeedPolicy;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.Horse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Optional Trotting Wagons 21.0.2 integration, off until the in-world comparison is complete. */
@Pseudo
@Mixin(targets = "net.favouriteless.trotting_wagons.common.entities.base.AbstractWagon", remap = false)
abstract class ConestogaSpeedCompatMixin {
    @Shadow(remap = false) private int speedLevel;
    @Shadow(remap = false) private UUID[] horseUuids;

    @ModifyExpressionValue(method = "handleAcceleration()V",
        at = @At(value = "FIELD", target = "Lnet/favouriteless/trotting_wagons/common/entities/base/AbstractWagon;speed:D", ordinal = 0, remap = false),
        remap = false, require = 0)
    private double realwalkers$conestogaGearTarget(double stock) {
        if (!Boolean.getBoolean("godone.conestogaSpeedCompat") || speedLevel != 2) return stock;
        var wagon = (Entity)(Object)this;
        if (!(wagon.level() instanceof ServerLevel level)
                || !BuiltInRegistries.ENTITY_TYPE.getKey(wagon.getType()).toString().equals("trotting_wagons:conestoga_wagon")
                || horseUuids == null || horseUuids.length != 2 || horseUuids[0] == null || horseUuids[1] == null
                || horseUuids[0].equals(horseUuids[1])) return stock;
        if (!(level.getEntity(horseUuids[0]) instanceof Horse left)
                || !(level.getEntity(horseUuids[1]) instanceof Horse right)) return stock;
        return WagonSpeedPolicy.perGear(stock, speedLevel, left.getAttributeValue(Attributes.MOVEMENT_SPEED),
                right.getAttributeValue(Attributes.MOVEMENT_SPEED));
    }
}
