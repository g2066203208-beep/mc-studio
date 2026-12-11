package dev.cloudwindow;

import dev.realwalkers.mixin.PortalClientEntityAccess;
import dev.realwalkers.mixin.PortalClientMapAccess;
import dev.realwalkers.mixin.PortalClientPlayerLevelAccess;
import dev.realwalkers.mixin.PortalPacketWorldAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Opt-in authoritative occupied portal transition with ordinary respawn as preflight fallback. */
@EventBusSubscriber(modid="realwalkers")
public final class PortalCommitQa {
    private static final boolean ENABLED=Boolean.getBoolean("nativecloud.portalDirectCommitQa");
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("portal_direct_commit");
    private record FacePose(java.util.UUID scene,net.minecraft.world.phys.Vec3 at,
       net.minecraft.world.phys.Vec3 motion,float yaw,float pitch) {}
    private record Authority(ServerPlayer player,FacePose face) {}
    private static final ThreadLocal<Authority> AUTHORITY=new ThreadLocal<>();
    private PortalCommitQa(){}

    record Commit(ClientboundRespawnPacket fallback,FacePose face) implements CustomPacketPayload {
        static final Type<Commit> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("native_cloud_window","occupied_commit"));
        static final StreamCodec<RegistryFriendlyByteBuf,Commit> CODEC=StreamCodec.of((buf,msg)->{
            ClientboundRespawnPacket.STREAM_CODEC.encode(buf,msg.fallback);
            buf.writeBoolean(msg.face!=null);
            if(msg.face!=null){
                buf.writeUUID(msg.face.scene);writeVec(buf,msg.face.at);writeVec(buf,msg.face.motion);
                buf.writeFloat(msg.face.yaw);buf.writeFloat(msg.face.pitch);
            }
        },buf->{
            var fallback=ClientboundRespawnPacket.STREAM_CODEC.decode(buf);
            return new Commit(fallback,buf.readBoolean()
                ?new FacePose(buf.readUUID(),readVec(buf),readVec(buf),buf.readFloat(),buf.readFloat()):null);
        });
        private static void writeVec(RegistryFriendlyByteBuf b,net.minecraft.world.phys.Vec3 v){b.writeDouble(v.x);b.writeDouble(v.y);b.writeDouble(v.z);}
        private static net.minecraft.world.phys.Vec3 readVec(RegistryFriendlyByteBuf b){return new net.minecraft.world.phys.Vec3(b.readDouble(),b.readDouble(),b.readDouble());}
        @Override public Type<Commit> type(){return TYPE;}
    }

    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event){
        event.registrar("2").optional().playToClient(Commit.TYPE,Commit.CODEC,
            (message,ctx)->ctx.enqueueWork(()->Client.apply(message)));
    }

    static Entity change(ServerPlayer player,net.minecraft.world.level.portal.DimensionTransition transition){
        if(!ENABLED)return player.changeDimension(transition);
        return changeAuthorized(player,transition,null);
    }

    static Entity changeFace(ServerPlayer player,java.util.UUID scene,net.minecraft.world.level.portal.DimensionTransition transition){
        if(!player.connection.hasChannel(Commit.TYPE))return null;
        return changeAuthorized(player,transition,new FacePose(scene,transition.pos(),transition.speed(),transition.yRot(),transition.xRot()));
    }

    private static Entity changeAuthorized(ServerPlayer player,net.minecraft.world.level.portal.DimensionTransition transition,FacePose face){
        if(AUTHORITY.get()!=null)throw new IllegalStateException("nested portal transition");
        AUTHORITY.set(new Authority(player,face));
        try{return player.changeDimension(transition);}
        finally{AUTHORITY.remove();}
    }

    public static boolean sendIfAuthorized(ServerGamePacketListenerImpl recipient,ClientboundRespawnPacket packet){
        var authority=AUTHORITY.get();
        if(authority==null||authority.player.connection!=recipient||!recipient.hasChannel(Commit.TYPE))return false;
        PacketDistributor.sendToPlayer(authority.player,new Commit(packet,authority.face));
        return true;
    }

    private static final class Client {
        static void apply(Commit message){
            var mc=Minecraft.getInstance();
            var connection=mc.getConnection();
            if(connection==null)return;
            var p=mc.player;
            var packet=message.fallback();
            var info=packet.commonPlayerSpawnInfo();
            var face=message.face();
            var pose=face==null?SableClientHandoffQa.confirmedCommitPose(connection,info.dimension().location()):
                new SableClientHandoffQa.CommitPose(face.at,face.yaw,face.pitch);
            if(pose==null||p==null||mc.level==null||p.level()!=mc.level||p.isDeadOrDying()||p.isPassenger()||
                p.containerMenu!=p.inventoryMenu||mc.cameraEntity!=p||
                !(mc instanceof PortalCommitClientAccess engine)||!(connection instanceof PortalPacketWorldAccess network)||
                !(connection instanceof PreparedPortalCapacity capacity)){
                LOG.info("PORTAL_DIRECT_COMMIT rejected client preflight, ordinary fallback");
                connection.handleRespawn(packet);return;
            }
            var source=mc.level;
            var destination=face==null?SceneClient.prepareDirectPortalWorld(connection,info,mc.levelRenderer,
                capacity.realwalkers$portalViewDistance(),source.getServerSimulationDistance()):
                SceneClient.preparePairedFaceWorld(face.scene,connection,info,mc.levelRenderer,
                    capacity.realwalkers$portalViewDistance(),source.getServerSimulationDistance());
            if(destination==null||destination.getEntity(p.getId())!=null||source.getEntity(p.getId())!=p){
                LOG.info("PORTAL_DIRECT_COMMIT no valid retained world, ordinary fallback");
                connection.handleRespawn(packet);return;
            }
            if(face!=null)PortalAvatarWitness.before(p);
            var entity=(PortalClientEntityAccess)(Object)p;
            var playerLevel=(PortalClientPlayerLevelAccess)(Object)p;
            var previous=p.position();
            var velocity=p.getDeltaMovement();
            var oldYaw=p.getYRot();var oldPitch=p.getXRot();
            source.removeEntity(p.getId(),Entity.RemovalReason.CHANGED_DIMENSION);
            entity.realwalkers$setCrossingLevel(destination);
            playerLevel.realwalkers$setActualClientLevel(destination);
            entity.realwalkers$reviveCrossingClient();
            SableClientHandoffQa.applyCertifiedPose(p,pose);
            if(face!=null)p.setDeltaMovement(face.motion);
            destination.addEntity(p);
            if(destination.getEntity(p.getId())!=p){
                entity.realwalkers$setCrossingLevel(source);
                playerLevel.realwalkers$setActualClientLevel(source);
                entity.realwalkers$reviveCrossingClient();
                p.moveTo(previous.x,previous.y,previous.z,oldYaw,oldPitch);
                p.setDeltaMovement(velocity);
                source.addEntity(p);
                if(face!=null)PortalAvatarWitness.after(p,false);
                LOG.warn("PORTAL_DIRECT_COMMIT destination join rejected, ordinary fallback");
                connection.handleRespawn(packet);return;
            }
            ((PortalClientMapAccess)(Object)destination).realwalkers$addPortalMaps(((PortalClientMapAccess)(Object)source).realwalkers$getPortalMaps());
            network.realwalkers$setTrackedWorld(destination);
            network.realwalkers$setTrackedWorldData(destination.getLevelData());
            if(face!=null)PortalDestinationIris.armAdoption(source,destination);
            try{
                engine.realwalkers$bindOccupiedPortalWorld(destination);
            }finally{
                if(face!=null)PortalDestinationIris.clearAdoption();
            }
            p.setLastDeathLocation(info.lastDeathLocation());
            p.setPortalCooldown(info.portalCooldown());
            mc.gameMode.setLocalMode(info.gameType(),info.previousGameType());
            if(face!=null)PortalAvatarWitness.after(p,true);
            LOG.info("PORTAL_DIRECT_COMMIT kept same client player id={} source={} destination={} renderer={}",
                p.getId(),source.dimension().location(),destination.dimension().location(),System.identityHashCode(mc.levelRenderer));
        }
    }
}
