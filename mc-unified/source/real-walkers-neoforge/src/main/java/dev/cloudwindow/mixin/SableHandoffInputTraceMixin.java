package dev.realwalkers.mixin;

import dev.cloudwindow.SableRiderSpanLab;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Movement probe and opt-in short handoff fence, QA artifacts only. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class SableHandoffInputTraceMixin {
    @Shadow public ServerPlayer player;
    @Inject(method="handleMovePlayer",at=@At("HEAD"),require=1,cancellable=true)
    private void realwalkers$beforeSableHandoffMove(ServerboundMovePlayerPacket packet,CallbackInfo ci){
        if(player.server.isSameThread()&&packet.hasPosition()){
            SableRiderSpanLab.traceNativeMove(player,packet,true);
            if(SableRiderSpanLab.holdEarlyWorldMove(player,packet))ci.cancel();
        }
    }
    @Inject(method="handleMovePlayer",at=@At("RETURN"),require=1)
    private void realwalkers$afterSableHandoffMove(ServerboundMovePlayerPacket packet,CallbackInfo ci){
        if(player.server.isSameThread()&&packet.hasPosition())
            SableRiderSpanLab.traceNativeMove(player,packet,false);
    }
}
