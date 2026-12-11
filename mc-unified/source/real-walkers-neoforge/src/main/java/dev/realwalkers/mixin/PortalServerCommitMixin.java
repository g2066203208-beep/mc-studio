package dev.realwalkers.mixin;
import dev.cloudwindow.PortalCommitQa;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
@Mixin(ServerPlayer.class)
abstract class PortalServerCommitMixin {
    @Redirect(method="changeDimension(Lnet/minecraft/world/level/portal/DimensionTransition;)Lnet/minecraft/world/entity/Entity;",
        at=@At(value="INVOKE",target="Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"),require=0)
    private void realwalkers$sendOccupiedCommit(ServerGamePacketListenerImpl connection,Packet<?> packet){
        if(packet instanceof ClientboundRespawnPacket p&&PortalCommitQa.sendIfAuthorized(connection,p))return;
        connection.send(packet);
    }
}
