package dev.realwalkers.mixin;
import dev.realwalkers.RobotAssembly;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(AbstractContainerMenu.class)
abstract class RobotWorkbenchValidityMixin {
    @Inject(method="stillValid(Lnet/minecraft/world/inventory/ContainerLevelAccess;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/block/Block;)Z",at=@At("HEAD"),cancellable=true)
    private static void realwalkers$remoteTable(ContainerLevelAccess c,Player p,Block b,CallbackInfoReturnable<Boolean> cb){
        if(c.evaluate((level,spot)->RobotAssembly.permitsMenu(p,level,spot,b),false))cb.setReturnValue(true);
    }
}
