package dev.realwalkers.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Access declarations sit on the owning native superclass, not on AbstractWagon. */
@Pseudo
@Mixin(targets="net.favouriteless.trotting_wagons.common.entities.base.AbstractGeckolibVehicle",remap=false)
public interface GodoneWagonNativeInput {
    @Accessor(value="leftImpulse",remap=false)
    void godone$setSteeringImpulse(float input);
    @Accessor(value="isReversing",remap=false)
    void godone$setReverse(boolean reverse);
}
