package dev.cloudwindow;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.neoforged.neoforge.network.PacketDistributor;

/** Streams the stock cloud-gate scene pieces, with bounded native chunk tickets.
 * Intentionally does not acknowledge scene readiness or transport a player.
 */
public final class VerticalFrameChunks implements AutoCloseable {
    private static final int WIDTH=2,REACH=2,MAX_PACKET=900_000;
    private static final TicketType<UUID> VIEW=TicketType.create("realwalkers_vertical_frame",Comparator.<UUID>naturalOrder(),120);
    private final ServerLevel origin,destination;
    private final UUID player,nonce;
    private final int x0,z0,anchorY,expires;
    private final BlockPos sourceMouth;
    private int next;
    private boolean closed;

    public VerticalFrameChunks(ServerPlayer from,ServerLevel to,BlockPos sourceMouth,BlockPos destinationMouth,UUID nonce){
        this.origin=from.serverLevel();destination=to;
        player=from.getUUID();this.nonce=java.util.Objects.requireNonNull(nonce);this.sourceMouth=sourceMouth.immutable();
        if(to==origin||to.getServer()!=origin.getServer()||!(to.dimension().location().toString().equals("realwalkers:painting_world")
            ||origin.dimension().location().toString().equals("realwalkers:painting_world")))
            throw new IllegalArgumentException("distinct real painting scene required");
        if(!near(from))throw new IllegalArgumentException("must be next to the mouth");
        x0=(destinationMouth.getX()-8)>>4;z0=(destinationMouth.getZ()-8)>>4;
        anchorY=destinationMouth.getY();expires=origin.getServer().getTickCount()+100;
        var cache=destination.getChunkSource();
        for(int i=0;i<WIDTH*WIDTH;i++)cache.addRegionTicket(VIEW,chunk(i),REACH,nonce);
    }
    private boolean near(ServerPlayer p){
        return p.serverLevel()==origin&&p.getUUID().equals(player)&&sourceMouth.distToCenterSqr(p.position())<=12*12;
    }
    private ChunkPos chunk(int i){return new ChunkPos(x0+i%WIDTH,z0+i/WIDTH);}
    public boolean poll(ServerPlayer p){
        if(closed)return false;
        if(!near(p)||origin.getServer().getTickCount()>=expires){close();return false;}
        if(next>=WIDTH*WIDTH)return true;
        var dst=chunk(next);var cache=destination.getChunkSource();
        var actual=cache.getChunkNow(dst.x,dst.z);
        if(actual==null)return true;
        var type=destination.dimensionTypeRegistration().unwrapKey();
        if(type.isEmpty()){close();return false;}
        var b=new RegistryFriendlyByteBuf(Unpooled.buffer(),destination.registryAccess());
        try{
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(b,new ClientboundLevelChunkWithLightPacket(actual,cache.getLightEngine(),null,null));
            if(b.readableBytes()>MAX_PACKET){close();return false;}
            PacketDistributor.sendToPlayer(p,new ScenePackets.Piece(nonce,destination.dimension().location(),type.orElseThrow().location(),
                BiomeManager.obfuscateSeed(destination.getSeed()),cache.getGenerator() instanceof FlatLevelSource,anchorY,dst.x,dst.z,ByteBufUtil.getBytes(b)));
            next++;
            return true;
        }finally{b.release();}
    }
    public int sent(){return next;}
    @Override public void close(){
        if(closed)return;closed=true;
        for(int i=0;i<WIDTH*WIDTH;i++)destination.getChunkSource().removeRegionTicket(VIEW,chunk(i),REACH,nonce);
    }
}
