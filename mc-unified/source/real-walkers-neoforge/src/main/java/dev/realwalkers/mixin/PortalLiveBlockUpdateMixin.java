package dev.realwalkers.mixin;

import dev.cloudwindow.NativeCloud;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class PortalLiveBlockUpdateMixin {
    @Inject(method="sendBlockUpdated",at=@At("TAIL"),require=0)
    private void realwalkers$relayVisibleChange(BlockPos pos,BlockState before,BlockState after,int flags,CallbackInfo ci){
        if(before!=after)NativeCloud.destinationBlockChanged((ServerLevel)(Object)this,pos,after);
    }
}
