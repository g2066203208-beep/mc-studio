package dev.realwalkers.mixin;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Copy network-backed limb state into the untracked NPC player proxy. */
@Mixin(WalkAnimationState.class)
public interface WalkerGaitAccess {
   @Accessor("speedOld")
   float godone$getPreviousSpeed();

   @Accessor("speedOld")
   void godone$setPreviousSpeed(float speed);

   @Accessor("position")
   void godone$setGaitPosition(float phase);
}
