package dev.realwalkers.mixin;

import dev.realwalkers.WalkerPlayerView;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(
   targets = {"strm.touchnmotion.interaction.DrawnEntities"},
   remap = false
)
abstract class TouchDrawnEntityMixin {
   @Inject(
      method = {"inWorld"},
      at = {@At("HEAD")},
      cancellable = true,
      require = 0,
      remap = false
   )
   private static void realwalkers$acceptTrackedBackingMob(Entity var0, CallbackInfoReturnable<Boolean> var1) {
      if (WalkerPlayerView.backsTrackedWalker(var0)) {
         var1.setReturnValue(true);
      }
   }
}
