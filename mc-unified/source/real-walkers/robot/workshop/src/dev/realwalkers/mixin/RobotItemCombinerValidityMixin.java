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

@Mixin(ItemCombinerMenu.class)
abstract class RobotItemCombinerValidityMixin {
    @Shadow @Final protected ContainerLevelAccess access;

    @Inject(method="stillValid",at=@At("HEAD"),cancellable=true)
    private void realwalkers$remoteCombiner(Player player, CallbackInfoReturnable<Boolean> result) {
        // Only the exact server menu opened for the owner and a still-valid assembly cell.
        // Vanilla blocks outside the robot keep their standard distance check.
        if(access.evaluate((level,pos) -> RobotAssembly.permitsMenu(player,level,pos,level.getBlockState(pos).getBlock()), false))
            result.setReturnValue(true);
    }
}
