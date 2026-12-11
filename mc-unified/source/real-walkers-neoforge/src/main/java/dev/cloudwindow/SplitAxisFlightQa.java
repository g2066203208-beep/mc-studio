package dev.cloudwindow;

import angelgate.Gate;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.LoggerFactory;

/** Explicit fresh-world fixture for one genuine vertical connection. Never opens in an existing save. */
@EventBusSubscriber(modid="realwalkers")
public final class SplitAxisFlightQa {
    public static final String WORLD_NAME="QA X0 Two Worlds";
    static final boolean ENABLED=Boolean.getBoolean("nativecloud.splitAxisFlightQa");
    static final int WIDTH=10, FIRST=-5, TARGET_Y=56;
    private static final TicketType<UUID> TICKET=TicketType.create("realwalkers_split_axis",UUID::compareTo,3800);
    private static final org.slf4j.Logger LOG=LoggerFactory.getLogger("portal_x0_flight");
    private static Run run;
    static View client;
    private static final class Run {
        final UUID player,scene=UUID.randomUUID();
        final ServerLevel origin,nether;
        final int floor,opened;
        int pieces;
        boolean ready;
        Run(ServerPlayer p,ServerLevel target,int floor){
            player=p.getUUID();origin=p.serverLevel();nether=target;this.floor=floor;opened=p.server.getTickCount();
        }
    }

    record View(UUID session,int sourceGround,int targetGround,boolean open) implements CustomPacketPayload {
        private static final Type<View> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","split_axis_qa"));
        private static final StreamCodec<RegistryFriendlyByteBuf,View> CODEC=StreamCodec.of(
            (b,v)->{b.writeUUID(v.session);b.writeVarInt(v.sourceGround);b.writeVarInt(v.targetGround);b.writeBoolean(v.open);},
            b->new View(b.readUUID(),b.readVarInt(),b.readVarInt(),b.readBoolean()));
        @Override public Type<View> type(){return TYPE;}
    }

    @SubscribeEvent public static void registerNetwork(RegisterPayloadHandlersEvent e){
        e.registrar("1").optional().playToClient(View.TYPE,View.CODEC,(view,ctx)->ctx.enqueueWork(()->{
            if(ENABLED)client=view.open()?view:null;
        }));
    }

    @SubscribeEvent public static void commands(RegisterCommandsEvent event){
        if(!ENABLED)return;
        event.getDispatcher().register(Commands.literal("qasplitaxis").requires(s->s.hasPermission(2)).executes(ctx->{
            var p=ctx.getSource().getPlayerOrException();
            var server=p.server;
            if(!server.isSingleplayer()||!WORLD_NAME.equals(server.getWorldData().getLevelName())||
               p.serverLevel()!=server.overworld()||run!=null)return 0;
            var nether=server.getLevel(Level.NETHER);
            if(nether==null)return 0;
            // Bounded course through the actual surface; one edge of the lowered
            // Heaven floor is visible alongside the X=0 flight line.
            int floor=server.overworld().getHeight(Heightmap.Types.WORLD_SURFACE,-2,-30);
            for(int z=-32;z<=39;z++)for(int x=-3;x<0;x++){
                var b=new BlockPos(x,floor-1,z);
                if(p.serverLevel().getBlockState(b).isAir())p.serverLevel().setBlockAndUpdate(b,Gate.CLOUD_BLOCK.get().defaultBlockState());
            }
            var s=new Run(p,nether,floor);
            for(int z=FIRST;z<FIRST+WIDTH;z++)for(int x=FIRST;x<FIRST+WIDTH;x++)
                nether.getChunkSource().addRegionTicket(TICKET,new ChunkPos(x,z),1,s.scene);
            run=s;
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying=true;
            p.getAbilities().setFlyingSpeed(0.010f);
            p.onUpdateAbilities();
            p.teleportTo(s.origin,-0.35,floor+5,-30,0,8);
            LOG.info("X0_AXIS_START trueSource={} trueDestination={} seamX=0 floorY={} targetBaseY={} awaitVisual=true",
                s.origin.dimension().location(),nether.dimension().location(),floor,TARGET_Y);
            return 1;
        }));
    }

    static void acknowledge(ServerPlayer player,ScenePackets.Ready ready){
        var s=run;
        if(s!=null&&s.player.equals(player.getUUID())&&s.scene.equals(ready.gate())){
            s.ready=true;
            LOG.info("X0_AXIS_TARGET_READY {} actual chunks; visual proof remains separate", WIDTH*WIDTH);
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        var s=run;
        if(s==null)return;
        var server=event.getServer();
        var p=server.getPlayerList().getPlayer(s.player);
        int elapsed=server.getTickCount()-s.opened;
        if(p==null||p.serverLevel()!=s.origin||elapsed>3600){
            for(int z=FIRST;z<FIRST+WIDTH;z++)for(int x=FIRST;x<FIRST+WIDTH;x++)
               s.nether.getChunkSource().removeRegionTicket(TICKET,new ChunkPos(x,z),1,s.scene);
            if(p!=null){
                PacketDistributor.sendToPlayer(p,new View(s.scene,s.floor,TARGET_Y,false));
                p.getAbilities().setFlyingSpeed(0.05f);
                p.onUpdateAbilities();
            }
            run=null;
            return;
        }
        if(elapsed%20==1){
            PacketDistributor.sendToPlayer(p,new View(s.scene,s.floor,TARGET_Y,true));
            PortalCloudAtmosphereQa.send(s.nether,p,s.scene);
        }
        if(elapsed%100==1&&s.ready)
            LOG.info("X0_AXIS_FLIGHT ageTicks={} dimension={} x={} y={} z={} flying={}",elapsed,p.serverLevel().dimension().location(),p.getX(),p.getY(),p.getZ(),p.getAbilities().flying);
        if(s.pieces>=WIDTH*WIDTH)return;
        int x=FIRST+s.pieces%WIDTH,z=FIRST+s.pieces/WIDTH;
        var chunk=s.nether.getChunkSource().getChunkNow(x,z);
        if(chunk==null)return;
        var dimensionType=s.nether.dimensionTypeRegistration().unwrapKey();
        if(dimensionType.isEmpty())return;
        var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),s.nether.registryAccess());
        try{
            var data=new ClientboundLevelChunkWithLightPacket(chunk,s.nether.getChunkSource().getLightEngine(),null,null);
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(buf,data);
            if(buf.readableBytes()>ScenePackets.MAX_BYTES)return;
            PacketDistributor.sendToPlayer(p,new ScenePackets.Piece(s.scene,s.nether.dimension().location(),dimensionType.get().location(),
                BiomeManager.obfuscateSeed(s.nether.getSeed()),false,HeavenReturnWindow.encodeHeight(TARGET_Y,WIDTH),
                x,z,ByteBufUtil.getBytes(buf)));
            s.pieces++;
        }finally{buf.release();}
    }

    static void clearClient(){client=null;}
    private SplitAxisFlightQa(){}
}
