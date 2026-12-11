package dev.cloudwindow;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Transfers a short-lived bounded patch of the real Overworld before a Heaven fall.
 * No pane, Preview, team check, or authority to teleport. Lack of a scene never
 * stops HeavenDownlink from returning the player.
 */
public final class HeavenReturnScene {
    private static final Logger LOG=LoggerFactory.getLogger("heaven_return_prewarm");
    private static final boolean ENABLED=Boolean.getBoolean("realwalkers.heaven.prewarmReturn");
    private static final TicketType<ChunkPos> RETURN_PREVIEW=TicketType.create(
        "realwalkers_heaven_return_preview",Comparator.comparingLong(ChunkPos::toLong),60);
    private static final boolean WIDE=Boolean.getBoolean("realwalkers.heaven.wideReturn");
    private static final int WIDTH=WIDE?(Boolean.getBoolean("realwalkers.heaven.viewportReturn")?HeavenReturnWindow.VIEWPORT:HeavenReturnWindow.WIDE):2;
    private static final int COUNT=WIDTH*WIDTH;
    private static final Map<ServerPlayer,Stage> ACTIVE=new WeakHashMap<>();
    private static final int LEAD_TICKS=5;
    // A fully covered viewport must not be discarded during a normal short wait.
    // Keep this below the client's detached-stage deadline (20 seconds).
    private static final int REFRESH_TICKS=WIDTH==HeavenReturnWindow.VIEWPORT?340:190;
    private static final int MAX_BYTES=900_000;

    private HeavenReturnScene(){}
    private static final class Stage {
        final UUID token=UUID.randomUUID();
        final int cx,cz;
        final long created;
        int next;
        boolean failed;
        Stage(int x,int z,long now){cx=x;cz=z;created=now;}
        boolean contains(int x,int z){return HeavenReturnWindow.contains(cx,x,WIDTH)&&HeavenReturnWindow.contains(cz,z,WIDTH);}
    }

    public static void forget(ServerPlayer player){ACTIVE.remove(player);}

    public static void warm(ServerPlayer player,ServerLevel target){
        if(!ENABLED||player.isPassenger()||player.isRemoved())return;
        if(HeavenAperturePriority.preferPhysical(player)){forget(player);return;}
        var world=player.serverLevel();
        long now=world.getGameTime();
        var velocity=player.getDeltaMovement();
        int x=Mth.floor(player.getX()+Mth.clamp(velocity.x*LEAD_TICKS,-7,7));
        int z=Mth.floor(player.getZ()+Mth.clamp(velocity.z*LEAD_TICKS,-7,7));
        Stage s=ACTIVE.get(player);
        boolean matches=s!=null&&s.contains(x>>4,z>>4)&&
            s.contains(player.getBlockX()>>4,player.getBlockZ()>>4);
        boolean center=matches&&HeavenReturnWindow.interior(s.cx,x>>4,WIDTH)
            &&HeavenReturnWindow.interior(s.cz,z>>4,WIDTH);
        // Wide prewarm may already cover only an edge after fast movement. Re-center
        // while stable, but do not invalidate a streamed usable scene on the last ticks of a fall.
        boolean descent=velocity.y<-.18&&player.getY()<=angelgate.Gate.HEAVEN_FLOOR+10;
        if(s==null||(WIDE
            ? HeavenReturnWindow.replace(now-s.created,matches,center,descent,s.next>=COUNT,REFRESH_TICKS)
            : !matches&&now-s.created>=18||now-s.created>=REFRESH_TICKS)){
            s=new Stage((x-8*(WIDTH-1))>>4,(z-8*(WIDTH-1))>>4,now);ACTIVE.put(player,s);
            LOG.info("HEAVEN_WARM staged token={} Overworld patch minChunk={},{} from {}",s.token,s.cx,s.cz,world.dimension().location());
        }
        if(s.failed||s.next>=COUNT)return;
        var dimType=target.dimensionTypeRegistration().unwrapKey();
        if(dimType.isEmpty()){s.failed=true;return;}
        if((now-s.created)%16==0){
            for(int dx=0;dx<WIDTH;dx+=2)for(int dz=0;dz<WIDTH;dz+=2){
                ChunkPos a=new ChunkPos(s.cx+dx,s.cz+dz), b=new ChunkPos(s.cx+dx+1,s.cz+dz+1);
                target.getChunkSource().addRegionTicket(RETURN_PREVIEW,a,1,a);
                target.getChunkSource().addRegionTicket(RETURN_PREVIEW,b,1,b);
            }
        }
        // Stream at most one full chunk per player per tick; do not synchronously generate.
        int cx=s.cx+s.next%WIDTH,cz=s.cz+s.next/WIDTH;
        var chunk=target.getChunkSource().getChunkNow(cx,cz);
        if(chunk==null)return;
        try{
            var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),target.registryAccess());
            try{
                var packet=new ClientboundLevelChunkWithLightPacket(chunk,target.getChunkSource().getLightEngine(),null,null);
                ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(buf,packet);
                if(buf.readableBytes()>MAX_BYTES){s.failed=true;return;}
                PacketDistributor.sendToPlayer(player,new ScenePackets.Piece(s.token,target.dimension().location(),
                    dimType.get().location(),BiomeManager.obfuscateSeed(target.getSeed()),
                    target.getChunkSource().getGenerator() instanceof FlatLevelSource,
                    HeavenReturnWindow.encodeHeight(target.getMaxBuildHeight()+2,WIDTH),cx,cz,ByteBufUtil.getBytes(buf)));
                if(++s.next==COUNT)LOG.info("HEAVEN_WARM streamed {} actual Overworld chunks minChunk={},{} token={}",COUNT,s.cx,s.cz,s.token);
            }finally{buf.release();}
        }catch(RuntimeException | LinkageError error){
            s.failed=true;LOG.warn("HEAVEN_WARM cancelled this preview without affecting actual return",error);
        }
    }
}
