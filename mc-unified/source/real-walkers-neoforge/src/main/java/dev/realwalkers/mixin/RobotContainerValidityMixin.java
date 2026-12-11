package dev.realwalkers.mixin;

import dev.realwalkers.RobotAssembly;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Container.class})
public interface RobotContainerValidityMixin {
   @Inject(
      method = {"stillValidBlockEntity(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/player/Player;F)Z"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void realwalkers$remoteEntity(BlockEntity var0, Player var1, float var2, CallbackInfoReturnable<Boolean> var3) {
      if (var0.getLevel() != null
         && RobotAssembly.permitsMenu(var1, var0.getLevel(), var0.getBlockPos(), var0.getBlockState().getBlock())
         && var0.getLevel().getBlockEntity(var0.getBlockPos()) == var0) {
         var3.setReturnValue(true);
      }
   }
}
