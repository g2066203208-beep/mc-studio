package dev.cloudwindow;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.joml.Vector3d;
import java.util.UUID;

/** Experimental occupied-crossing input handshake, not a permanent attachment or a teleport correction. */
@EventBusSubscriber(modid="realwalkers")
public final class SableClientHandoffQa {
    private static final boolean SEED_DESTINATION=Boolean.getBoolean("nativecloud.sableSeedArrivalPoseQa");
    private static final boolean ENABLED=Boolean.getBoolean("nativecloud.sableClientHandoffQa");
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("sable_client_handoff_qa");
    record Prepare(UUID hull,ResourceLocation from,ResourceLocation to,Vec3 arrival,Vec3 certifiedPlotFoot) implements CustomPacketPayload {
        static final Type<Prepare> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","sable_qa_rider_handoff"));
        static final StreamCodec<RegistryFriendlyByteBuf,Prepare> CODEC=StreamCodec.of(
            (b,p)->{b.writeUUID(p.hull);b.writeResourceLocation(p.from);b.writeResourceLocation(p.to);
                b.writeDouble(p.arrival.x);b.writeDouble(p.arrival.y);b.writeDouble(p.arrival.z);
                b.writeDouble(p.certifiedPlotFoot.x);b.writeDouble(p.certifiedPlotFoot.y);b.writeDouble(p.certifiedPlotFoot.z);},
            b->new Prepare(b.readUUID(),b.readResourceLocation(),b.readResourceLocation(),
                new Vec3(b.readDouble(),b.readDouble(),b.readDouble()),new Vec3(b.readDouble(),b.readDouble(),b.readDouble())));
        @Override public Type<Prepare> type(){return TYPE;}
    }
    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event){
        event.registrar("1").optional().playToClient(Prepare.TYPE,Prepare.CODEC,
            (payload,context)->context.enqueueWork(()->Client.accept(payload)));
    }
    static void send(ServerPlayer rider,ServerSubLevel hull,ServerLevel to,Vec3 feet){
        if(ENABLED){
            var local=hull.logicalPose().transformPositionInverse(new Vector3d(feet.x,feet.y,feet.z));
            PacketDistributor.sendToPlayer(rider,new Prepare(hull.getUniqueId(),
                rider.serverLevel().dimension().location(),to.dimension().location(),feet,
                new Vec3(local.x,local.y,local.z)));
        }
    }
    /** True only while the exact destination client hull finishes its native initial load. */
    public static boolean waitBeforeSend(LocalPlayer player){return ENABLED&&Client.waitBeforeSend(player);}
    /** Applies the actual server-authored arrival to the new client player before any render. */
    public static void seedDestinationPose(ClientPacketListener connection,LocalPlayer player){
        if(ENABLED&&SEED_DESTINATION&&player!=null)Client.seedDestinationPose(connection,player);
    }
    record CommitPose(Vec3 arrival,float yaw,float pitch) {}
    static CommitPose confirmedCommitPose(ClientPacketListener connection,ResourceLocation to){
        var p=Client.handoff;
        var mc=Minecraft.getInstance();
        return p!=null&&p.connection==connection&&System.nanoTime()<p.deadline&&mc.level!=null
            &&p.request.from.equals(mc.level.dimension().location())&&p.request.to.equals(to)
            ?new CommitPose(p.request.arrival,p.yaw,p.pitch):null;
    }
    static void applyCertifiedPose(LocalPlayer player,CommitPose pose){
        var arrival=pose.arrival;
        player.moveTo(arrival.x,arrival.y,arrival.z,pose.yaw,pose.pitch);
        player.xOld=player.xo=arrival.x;
        player.yOld=player.yo=arrival.y;
        player.zOld=player.zo=arrival.z;
        player.yRotO=pose.yaw;player.xRotO=pose.pitch;
    }
    private static final class Client {
        private record Pending(Prepare request,ClientPacketListener connection,long deadline,float yaw,float pitch) {}
        private static Pending handoff;
        private static String lastStage;
        private static void report(String stage,Object detail){
            if(stage.equals(lastStage))return;
            lastStage=stage;
            LOG.info("SABLE_CLIENT_HANDOFF stage={} detail={}",stage,detail);
        }
        static void accept(Prepare p){
            if(!ENABLED)return;
            var mc=Minecraft.getInstance();
            if(mc.level==null||mc.player==null||mc.getConnection()==null||p.from.equals(p.to)
                ||!mc.level.dimension().location().equals(p.from)
                ||!finite(p.arrival)||!finite(p.certifiedPlotFoot))return;
            lastStage=null;
            handoff=new Pending(p,mc.getConnection(),System.nanoTime()+2_000_000_000L,mc.player.getYRot(),mc.player.getXRot());
            PortalNativeHullDrawProbe.arm(p.hull,p.from,p.to,mc.getConnection());
            LOG.info("SABLE_CLIENT_HANDOFF armed destination={} hull={}",p.to,p.hull);
        }
        static void seedDestinationPose(ClientPacketListener connection,LocalPlayer player){
            var p=handoff;
            if(p==null||p.connection!=connection||player.connection!=connection||System.nanoTime()>=p.deadline
                ||!p.request.to.equals(player.level().dimension().location()))return;
            var arrival=p.request.arrival;
            var before=player.position();
            player.moveTo(arrival.x,arrival.y,arrival.z,p.yaw,p.pitch);
            player.xOld=player.xo=arrival.x;
            player.yOld=player.yo=arrival.y;
            player.zOld=player.zo=arrival.z;
            player.yRotO=p.yaw;player.xRotO=p.pitch;
            LOG.info("SABLE_CLIENT_HANDOFF seeded authoritative destination pose before first render: {} -> {}",before,arrival);
        }
        static boolean waitBeforeSend(LocalPlayer player){
            var p=handoff;if(p==null)return false;
            var world=player.level();
            var dimension=world.dimension().location();
            var request=p.request;
            if(p.connection!=player.connection||System.nanoTime()>=p.deadline
                ||(!request.from.equals(dimension)&&!request.to.equals(dimension))){
                LOG.info("SABLE_CLIENT_HANDOFF cleared without binding destination={}",dimension);
                handoff=null;return false;
            }
            if(!request.to.equals(dimension)){report("await-dimension",dimension);return false;}
            // Walk-off or a different spawn is not a warrant to drag a player back.
            var pos=player.position();
            double ax=pos.x-request.arrival.x, az=pos.z-request.arrival.z, ay=pos.y-request.arrival.y;
            double horizontalArrival2=ax*ax+az*az;
            // Initial world Y is stale while a descending hull continues ticking. Keep the
            // guard strict horizontally and reject jumps/large departures without using Y as a sphere.
            if(horizontalArrival2>2.25||ay>1.5||ay< -3.0||player.input.jumping){
                report("left-arrival-envelope",java.util.List.of(horizontalArrival2,ay));
                handoff=null;return false;
            }
            var plots=SubLevelContainer.getContainer(world);
            if(plots==null){report("await-plot-container",dimension);return true;}
            if(!(plots.getSubLevel(request.hull) instanceof ClientSubLevel ship)){report("await-native-hull",request.hull);return true;}
            if(!ship.isFinalized()){report("await-finalize",request.hull);return true;}
            var foot=ship.logicalPose().transformPositionInverse(new Vector3d(pos.x,pos.y,pos.z));
            BlockPos block=deckAt(player,foot);
            if(block==null&&horizontalArrival2<=.49&&player.getDeltaMovement().y<=.15){
                // The native hull can already be indexed while its first logical pose is ahead of
                // the arrival packet. Validate the same server-certified anchor against this
                // finalized plot's ACTUAL collision shape, with bounded pose disagreement.
                var anchor=request.certifiedPlotFoot;
                var worldAnchor=ship.logicalPose().transformPosition(new Vector3d(anchor.x,anchor.y,anchor.z));
                double dx=worldAnchor.x-pos.x,dz=worldAnchor.z-pos.z,dy=worldAnchor.y-pos.y;
                // The fallback still certifies the latest hull-relative support directly under
                // the feet; it never snaps position or extends the movement fence.
                if(dx*dx+dz*dz<=.16&&dy>=-.85&&dy<=1.35){
                    block=deckAt(player,new Vector3d(anchor.x,anchor.y,anchor.z));
                    // Both points must refer to the same column, not a different nearby deck.
                    if(block!=null&&(block.getX()!=BlockPos.containing(foot.x,foot.y,foot.z).getX()
                        ||block.getZ()!=BlockPos.containing(foot.x,foot.y,foot.z).getZ()))block=null;
                    if(block!=null)report("certified-plot-foot",java.util.List.of(block,dy));
                }
            }
            if(block==null){report("await-foot-collision",foot);return true;}
            var nativeMovement=(EntityMovementExtension)(Object)player;
            nativeMovement.sable$setTrackingSubLevel(ship);
            if(nativeMovement.sable$getTrackingSubLevel()!=ship){report("await-native-tracking",request.hull);return true;}
            handoff=null;
            LOG.info("SABLE_CLIENT_HANDOFF native deck restored dimension={} block={}",dimension,block);
            return false;
        }
    }
    private static boolean finite(Vec3 v){return Double.isFinite(v.x)&&Double.isFinite(v.y)&&Double.isFinite(v.z);}
    private static BlockPos deckAt(LocalPlayer player, Vector3d foot){
        var world=player.level();
        var block=BlockPos.containing(foot.x,foot.y-.08,foot.z);
        var state=world.getBlockState(block);
        double x=foot.x-block.getX(),z=foot.z-block.getZ(),y=foot.y-block.getY();
        for(var shape:state.getCollisionShape(world,block).toAabbs()){
            if(x>=shape.minX&&x<=shape.maxX&&z>=shape.minZ&&z<=shape.maxZ
                &&y>=shape.maxY-.08&&y<=shape.maxY+.18)return block;
        }
        return null;
    }
    private SableClientHandoffQa(){}
}
