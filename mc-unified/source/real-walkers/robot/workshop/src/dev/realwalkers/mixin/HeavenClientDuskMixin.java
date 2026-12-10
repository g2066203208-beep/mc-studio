package dev.realwalkers.mixin;

import angelgate.Gate;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ClientLevel.class)
abstract class HeavenClientDuskMixin {
    /** Override the inherited rendering clock without changing dayTime() or any server clock. */
    public float getTimeOfDay(float tickDelta){
        ClientLevel level=(ClientLevel)(Object)this;
        long visualTime=level.dimension().equals(Gate.HEAVEN)?12500L:level.dayTime();
        return level.dimensionType().timeOfDay(visualTime);
    }
}
