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
    private static final boolean ENABLED=Boolean.getBoolean("nativecloud.sableClientHandoffQa");
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("sable_client_handoff_qa");
    record Prepare(UUID hull,ResourceLocation from,ResourceLocation to,Vec3 arrival) implements CustomPacketPayload {
        static final Type<Prepare> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","sable_qa_rider_handoff"));
        static final StreamCodec<RegistryFriendlyByteBuf,Prepare> CODEC=StreamCodec.of(
            (b,p)->{b.writeUUID(p.hull);b.writeResourceLocation(p.from);b.writeResourceLocation(p.to);
                b.writeDouble(p.arrival.x);b.writeDouble(p.arrival.y);b.writeDouble(p.arrival.z);},
            b->new Prepare(b.readUUID(),b.readResourceLocation(),b.readResourceLocation(),
                new Vec3(b.readDouble(),b.readDouble(),b.readDouble())));
        @Override public Type<Prepare> type(){return TYPE;}
    }
    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event){
        event.registrar("1").optional().playToClient(Prepare.TYPE,Prepare.CODEC,
            (payload,context)->context.enqueueWork(()->Client.accept(payload)));
    }
    static void send(ServerPlayer rider,ServerSubLevel hull,ServerLevel to,Vec3 feet){
        if(ENABLED)PacketDistributor.sendToPlayer(rider,new Prepare(hull.getUniqueId(),
            rider.serverLevel().dimension().location(),to.dimension().location(),feet));
    }
    /** True only while the exact destination client hull finishes its native initial load. */
    public static boolean waitBeforeSend(LocalPlayer player){return ENABLED&&Client.waitBeforeSend(player);}
    private static final class Client {
        private record Pending(Prepare request,ClientPacketListener connection,long deadline) {}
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
            if(mc.level==null||mc.getConnection()==null||p.from.equals(p.to)
                ||!mc.level.dimension().location().equals(p.from)
                ||!Double.isFinite(p.arrival.x)||!Double.isFinite(p.arrival.y)||!Double.isFinite(p.arrival.z))return;
            lastStage=null;
            handoff=new Pending(p,mc.getConnection(),System.nanoTime()+2_000_000_000L);
            LOG.info("SABLE_CLIENT_HANDOFF armed destination={} hull={}",p.to,p.hull);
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
            double displacement2=player.position().distanceToSqr(request.arrival);
            if(displacement2>2.25){report("left-arrival-envelope",displacement2);handoff=null;return false;}
            var plots=SubLevelContainer.getContainer(world);
            if(plots==null){report("await-plot-container",dimension);return true;}
            if(!(plots.getSubLevel(request.hull) instanceof ClientSubLevel ship)){report("await-native-hull",request.hull);return true;}
            if(!ship.isFinalized()){report("await-finalize",request.hull);return true;}
            var pos=player.position();
            var foot=ship.logicalPose().transformPositionInverse(new Vector3d(pos.x,pos.y,pos.z));
            var block=BlockPos.containing(foot.x,foot.y-.08,foot.z);
            var state=world.getBlockState(block);
            boolean supported=false;
            for(var shape:state.getCollisionShape(world,block).toAabbs()){
                double x=foot.x-block.getX(),z=foot.z-block.getZ(),y=foot.y-block.getY();
                if(x>=shape.minX&&x<=shape.maxX&&z>=shape.minZ&&z<=shape.maxZ&&y>=shape.maxY-.08&&y<=shape.maxY+.18){
                    supported=true;break;
                }
            }
            if(!supported){report("await-foot-collision", java.util.List.of(block,foot,state.toString()));return true;}
            var nativeMovement=(EntityMovementExtension)(Object)player;
            nativeMovement.sable$setTrackingSubLevel(ship);
            if(nativeMovement.sable$getTrackingSubLevel()!=ship){report("await-native-tracking",request.hull);return true;}
            handoff=null;
            LOG.info("SABLE_CLIENT_HANDOFF native deck restored dimension={} block={}",dimension,block);
            return false;
        }
    }
    private SableClientHandoffQa(){}
}
