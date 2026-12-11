package dev.realwalkers.mixin;

import dev.cloudwindow.PreparedPortalCapacity;
import dev.cloudwindow.SceneClient;
import dev.cloudwindow.SableClientHandoffQa;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.function.Supplier;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientPacketListener.class)
abstract class PreparedPortalRespawnMixin implements PreparedPortalCapacity {
    @Shadow private int serverChunkRadius;
    @Override public int realwalkers$portalViewDistance(){return serverChunkRadius;}

    @Inject(method="handleRespawn",at=@At("RETURN"),require=0)
    private void realwalkers$seedSableArrival(ClientboundRespawnPacket packet,CallbackInfo ci){
        SableClientHandoffQa.seedDestinationPose((ClientPacketListener)(Object)this,Minecraft.getInstance().player);
    }

    @Redirect(method="handleRespawn",at=@At(value="NEW",target="net/minecraft/client/multiplayer/ClientLevel"),require=0)
    private ClientLevel realwalkers$makeRespawnLevel(ClientPacketListener connection,ClientLevel.ClientLevelData data,
            ResourceKey<Level> dimension,Holder<DimensionType> type,int radius,int simulation,
            Supplier<ProfilerFiller> profiler,LevelRenderer renderer,boolean debug,long seed){
        var staged=SceneClient.adoptPreparedLevel(connection,dimension,type,renderer,radius,simulation,debug,seed);
        return staged!=null?staged:new ClientLevel(connection,data,dimension,type,radius,simulation,profiler,renderer,debug,seed);
    }
}
