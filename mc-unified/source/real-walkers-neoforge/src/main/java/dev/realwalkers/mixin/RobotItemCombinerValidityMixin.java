package dev.realwalkers.mixin;

import dev.realwalkers.RobotAssembly;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ItemCombinerMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({ItemCombinerMenu.class})
abstract class RobotItemCombinerValidityMixin {
   @Shadow
   @Final
   protected ContainerLevelAccess access;

   @Inject(
      method = {"stillValid"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void realwalkers$remoteCombiner(Player var1, CallbackInfoReturnable<Boolean> var2) {
      if ((Boolean)(Object)this.access.evaluate((var1x, var2x) -> RobotAssembly.permitsMenu(var1, var1x, var2x, var1x.getBlockState(var2x).getBlock()), false)) {
         var2.setReturnValue(true);
      }
   }
}
