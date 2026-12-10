package dev.realwalkers.mixin;
import dev.realwalkers.RobotAssembly;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(Container.class)
public interface RobotContainerValidityMixin {
    @Inject(method="stillValidBlockEntity(Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/player/Player;F)Z",at=@At("HEAD"),cancellable=true)
    private static void realwalkers$remoteEntity(BlockEntity b,Player p,float distance,CallbackInfoReturnable<Boolean> cb){
        if(b.getLevel()!=null && RobotAssembly.permitsMenu(p,b.getLevel(),b.getBlockPos(),b.getBlockState().getBlock())
            && b.getLevel().getBlockEntity(b.getBlockPos())==b)cb.setReturnValue(true);
    }
}
