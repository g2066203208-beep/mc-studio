package dev.cloudwindow;

import net.minecraft.client.Minecraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.UUID;

@EventBusSubscriber(modid="realwalkers")
public final class PortalCloudAtmosphereQa {
    static final boolean ENABLED=Boolean.getBoolean("nativecloud.wideTargetCloudsQa");
    private static final java.util.LinkedHashMap<UUID, Sample> active = new java.util.LinkedHashMap<>();
    record Sky(UUID scene,ResourceLocation destination,long tick,long daylight,float rain,float thunder)
        implements CustomPacketPayload{
        static final Type<Sky> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","wide_target_clouds_qa"));
        static final StreamCodec<RegistryFriendlyByteBuf,Sky> CODEC=StreamCodec.of(
            (b,s)->{b.writeUUID(s.scene);b.writeResourceLocation(s.destination);b.writeLong(s.tick);
                b.writeLong(s.daylight);b.writeFloat(s.rain);b.writeFloat(s.thunder);},
            b->new Sky(b.readUUID(),b.readResourceLocation(),b.readLong(),b.readLong(),b.readFloat(),b.readFloat()));
        @Override public Type<Sky> type(){return TYPE;}
    }
    private record Sample(Sky sky,Object connection,long received) {}
    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event){
        event.registrar("1").optional().playToClient(Sky.TYPE,Sky.CODEC,(sky,ctx)->ctx.enqueueWork(()->{
            var connection=Minecraft.getInstance().getConnection();
            if(ENABLED&&connection!=null&&Float.isFinite(sky.rain)&&Float.isFinite(sky.thunder)){
                long now=System.nanoTime();
                active.values().removeIf(sample->sample.connection!=connection||now-sample.received>=3_000_000_000L);
                active.put(sky.scene,new Sample(sky,connection,now));
                while(active.size()>8)active.pollFirstEntry();
            }
        }));
    }
    static void send(ServerLevel target,ServerPlayer player,UUID scene){
        if(ENABLED)PacketDistributor.sendToPlayer(player,new Sky(scene,target.dimension().location(),target.getGameTime(),
            target.getDayTime(),target.getRainLevel(1f),target.getThunderLevel(1f)));
    }
    static Sky get(UUID scene,ResourceLocation target){
        var a=active.get(scene); return a!=null&&a.connection==Minecraft.getInstance().getConnection()&&System.nanoTime()-a.received<3_000_000_000L
            &&a.sky.scene.equals(scene)&&a.sky.destination.equals(target)?a.sky:null;
    }
    private PortalCloudAtmosphereQa(){}
}
