package dev.realwalkers.mixin;

import angelgate.Gate;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({ClientLevel.class})
abstract class HeavenClientDuskMixin {
   public float getTimeOfDay(float var1) {
      ClientLevel var2 = (ClientLevel)(Object)this;
      long var3 = var2.dimension().equals(Gate.HEAVEN) ? 12500L : var2.dayTime();
      return var2.dimensionType().timeOfDay(var3);
   }
}
