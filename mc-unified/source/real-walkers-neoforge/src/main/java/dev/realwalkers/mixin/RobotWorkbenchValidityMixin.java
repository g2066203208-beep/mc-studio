package dev.realwalkers.mixin;

import dev.realwalkers.RobotAssembly;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({AbstractContainerMenu.class})
abstract class RobotWorkbenchValidityMixin {
   @Inject(
      method = {"stillValid(Lnet/minecraft/world/inventory/ContainerLevelAccess;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/block/Block;)Z"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void realwalkers$remoteTable(ContainerLevelAccess var0, Player var1, Block var2, CallbackInfoReturnable<Boolean> var3) {
      if ((Boolean)var0.evaluate((var2x, var3x) -> RobotAssembly.permitsMenu(var1, var2x, var3x, var2), false)) {
         var3.setReturnValue(true);
      }
   }
}
