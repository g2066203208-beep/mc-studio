package dev.cloudwindow;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.LoggerFactory;

/** QA only: reuses the actual destination chunk payload and mesh ACK for the occupied craft route. */
public final class SableOccupiedScenePrewarm {
    public static final boolean ENABLED=Boolean.getBoolean("nativecloud.sableOccupiedPreparedSceneQa");
    private static final boolean ADOPT=Boolean.getBoolean("nativecloud.detachedAdoptTest");
    private static final boolean SHOWCASE_LEASE=Boolean.getBoolean("nativecloud.portalShowcaseCameraQa");
    private static final long LIFE=Boolean.getBoolean("nativecloud.sableOccupiedRoundTripQa")?3000:Boolean.getBoolean("nativecloud.sableSeamParkQa")?2050:SHOWCASE_LEASE?1500:240;
    static final int WIDTH=Boolean.getBoolean("nativecloud.sableLargeShowcase")?4:2;
    static final int COUNT=WIDTH*WIDTH;
    private static final int MAX_PACKET_BYTES=900_000;
    private static final org.slf4j.Logger LOG=LoggerFactory.getLogger("sable_occupied_scene_qa");
    private static Stage stage;
    record Address(int cx,int cz){
        int chunkX(int i){return cx+i%WIDTH;}
        int chunkZ(int i){return cz+i/WIDTH;}
        boolean contains(double x,double z){return Double.isFinite(x)&&Double.isFinite(z)
            &&HeavenReturnWindow.contains(cx,net.minecraft.util.Mth.floor(x)>>4,WIDTH)
            &&HeavenReturnWindow.contains(cz,net.minecraft.util.Mth.floor(z)>>4,WIDTH);}
    }
    private static final class Stage {
        final UUID token=UUID.randomUUID();
        final ServerPlayer player;
        final ServerLevel source,destination;
        final Address address;
        final long start;
        int next;
        long nextSnapshot,sentAt;
        int retries;
        Integer anchor;
        boolean ack;
        Stage(ServerPlayer player,ServerLevel destination,Address address){
            this.player=player;this.source=player.serverLevel();this.destination=destination;this.address=address;
            this.start=source.getGameTime();
        }
    }
    static void begin(ServerPlayer rider,ServerLevel destination,int x,int z){
        if(!ENABLED)return;
        if(!ADOPT)throw new IllegalStateException("Sable occupied scene QA additionally requires nativecloud.detachedAdoptTest");
        boolean fromHeaven=rider.serverLevel().dimension().equals(angelgate.Gate.HEAVEN);
        boolean fromOverworld=rider.serverLevel().dimension().equals(net.minecraft.world.level.Level.OVERWORLD);
        boolean toHeaven=destination.dimension().equals(angelgate.Gate.HEAVEN);
        boolean toOverworld=destination.dimension().equals(net.minecraft.world.level.Level.OVERWORLD);
        if(!HeavenReturnWindow.isPairedRoute(fromHeaven,fromOverworld,toHeaven,toOverworld))
            throw new IllegalStateException("occupied scene requires the Heaven/Overworld pair");
        if(fromOverworld&&!Boolean.getBoolean("nativecloud.sableOccupiedRoundTripQa"))
            throw new IllegalStateException("reverse occupied scene is an explicit round-trip QA mode");
        stage=new Stage(rider,destination,new Address((x>>4)-(WIDTH==4?2:0),(z>>4)-(WIDTH==4?2:0)));
        LOG.info("SABLE_SCENE_PREPARE {} destination={} minChunk={},{}",stage.token,destination.dimension().location(),stage.address.cx(),stage.address.cz());
    }
    static void pump(ServerPlayer rider){
        var s=stage;
        if(!ENABLED||s==null||s.player!=rider||s.ack&&!SHOWCASE_LEASE)return;
        if(!valid(s))throw new IllegalStateException("occupied scene QA expired or changed rider/world");
        if(SHOWCASE_LEASE&&s.ack&&SableRiderSpanLab.craft!=null&&
           SableRiderSpanLab.craft.getLevel()==rider.serverLevel()&&validColumn(s,rider.position().x,rider.position().z)){
            long now=s.source.getGameTime();
            if(now>=s.nextSnapshot){
                s.nextSnapshot=now+20;
                PortalCloudAtmosphereQa.send(s.destination,rider,s.token);
            }
        }
        if(s.ack)return;
        if(s.next>=COUNT){
            if(!Boolean.getBoolean("nativecloud.sableOccupiedRoundTripQa")||s.source.getGameTime()-s.sentAt<600||s.retries>=3)return;
            s.next=0;s.retries++;
            LOG.warn("SABLE_SCENE_RETRY token={} attempt={} no client mesh ACK",s.token,s.retries);
        }
        var target=s.destination;
        var pos=new ChunkPos(s.address.chunkX(s.next),s.address.chunkZ(s.next));
        var live=target.getChunkSource().getChunkNow(pos.x,pos.z);
        if(live==null)return; // use existing fixture's region tickets; do not block to generate missing chunks
        if(s.anchor==null){
            // The crossing arrives near build height; a Y=319 anchor would compile only air.
            // Select the real terrain height, without enabling the unrelated automatic Heaven stream.
            int x=pos.getMiddleBlockX(),z=pos.getMiddleBlockZ();
            s.anchor=target.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
        }
        var type=target.dimensionTypeRegistration().unwrapKey().orElseThrow();
        var data=new ClientboundLevelChunkWithLightPacket(live,target.getChunkSource().getLightEngine(),null,null);
        var buffer=new RegistryFriendlyByteBuf(Unpooled.buffer(),target.registryAccess());
        try{
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(buffer,data);
            if(buffer.readableBytes()>MAX_PACKET_BYTES)throw new IllegalStateException("occupied QA scene packet too large");
            PacketDistributor.sendToPlayer(rider,new ScenePackets.Piece(s.token,target.dimension().location(),
                type.location(),BiomeManager.obfuscateSeed(target.getSeed()),target.getChunkSource().getGenerator() instanceof FlatLevelSource,
                HeavenReturnWindow.encodeHeight(s.anchor,WIDTH),pos.x,pos.z,ByteBufUtil.getBytes(buffer)));
            if(++s.next==COUNT){
                s.sentAt=s.source.getGameTime();
                LOG.info("SABLE_SCENE_SENT {} chunks={} surfaceAnchorY={} retry={}",s.token,COUNT,s.anchor,s.retries);
                if(Boolean.getBoolean("nativecloud.sableOccupiedRoundTripQa"))PortalCloudAtmosphereQa.send(s.destination,rider,s.token);
            }
        }finally{buffer.release();}
    }
    /** Raw Ready type is package-private; the independent mixin invokes this public ABI. */
    public static void acknowledge(net.minecraft.world.entity.player.Player p,Object raw){
        var s=stage;
        if(!ENABLED||s==null||s.player!=p||!(raw instanceof ScenePackets.Ready ready)||!valid(s)
           ||!ackMatches(s.token,ready.gate(),s.next))return;
        if(!s.ack)LOG.info("SABLE_SCENE_ACK {} ready before deck release",s.token);
        s.ack=true;
    }
    static boolean ackMatches(UUID route,UUID token,int sent){return sent==COUNT&&route!=null&&route.equals(token);}
    static boolean ownsScene(ServerPlayer p,ServerLevel target){return ENABLED&&stage!=null&&stage.player==p&&stage.destination==target&&valid(stage);}
    static boolean ready(ServerPlayer p){var s=stage;return !ENABLED||s!=null&&s.player==p&&s.ack&&valid(s);}
    static boolean validArrival(ServerPlayer p,net.minecraft.world.phys.Vec3 expected){
        var s=stage;
        boolean valid=!ENABLED||ready(p)&&validColumn(s,expected.x,expected.z);
        if(!valid)LOG.warn("SABLE_SCENE_INVALID active={} ack={} source={} position={} address={}",s!=null,s!=null&&s.ack,p.serverLevel().dimension().location(),expected,s==null?null:s.address);
        return valid;
    }
    private static boolean validColumn(Stage s,double x,double z){
        if(!s.address.contains(x,z))return false;
        return !SHOWCASE_LEASE||s.destination.getChunkSource().getChunkNow(net.minecraft.util.Mth.floor(x)>>4,
            net.minecraft.util.Mth.floor(z)>>4)!=null;
    }
    static void discard(ServerPlayer rider){if(stage!=null&&stage.player==rider)stage=null;}
    private static boolean valid(Stage s){return s.player.serverLevel()==s.source&&!s.player.hasDisconnected()&&s.source.getGameTime()-s.start<=LIFE;}
    private SableOccupiedScenePrewarm(){}
}
