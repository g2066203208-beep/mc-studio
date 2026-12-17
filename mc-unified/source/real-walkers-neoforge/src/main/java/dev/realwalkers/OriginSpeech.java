package dev.realwalkers;

import java.util.*;
import java.util.function.Consumer;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@EventBusSubscriber(modid="realwalkers")
final class OriginSpeech {
    private OriginSpeech(){}
    private record Choice(UUID actor,int token,long end,Consumer<ServerPlayer> action){}
    private static final Map<UUID,Choice> CHOICES=new HashMap<>();
    private static int sequence;
    static boolean pending(ServerPlayer p,Walker speaker){
        var c=CHOICES.get(p.getUUID());return c!=null&&c.actor.equals(speaker.getUUID())&&c.end>=p.serverLevel().getGameTime();
    }
    static void show(ServerPlayer p,Walker actor,String line,String button,int style,Consumer<ServerPlayer> action){
        if(actor==null||!NetworkRegistry.hasChannel(p.connection,Say.TYPE.id()))return;
        int token=++sequence;int ticks=action==null?135:900;
        if(action==null)CHOICES.remove(p.getUUID());else CHOICES.put(p.getUUID(),new Choice(actor.getUUID(),token,p.serverLevel().getGameTime()+ticks,action));
        PacketDistributor.sendToPlayer(p,new Say(actor.getId(),token,line,button,style,ticks));
    }
    static void click(ServerPlayer p,int token){
        var c=CHOICES.get(p.getUUID());
        if(c==null||c.token!=token||c.end<p.serverLevel().getGameTime()||!p.isAlive()||p.isSpectator()
           ||!(p.serverLevel().getEntity(c.actor) instanceof Walker w)||!w.isAlive()||!p.closerThan(w,10)||!p.hasLineOfSight(w))return;
        CHOICES.remove(p.getUUID());c.action.accept(p);
    }
    @SubscribeEvent static void leave(PlayerEvent.PlayerLoggedOutEvent e){CHOICES.remove(e.getEntity().getUUID());}
    record Say(int entity,int token,String text,String button,int style,int ticks) implements CustomPacketPayload{
        static final Type<Say> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","origin_bubble"));
        static final StreamCodec<ByteBuf,Say> CODEC=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,Say::entity,ByteBufCodecs.VAR_INT,Say::token,ByteBufCodecs.stringUtf8(384),Say::text,
            ByteBufCodecs.stringUtf8(48),Say::button,ByteBufCodecs.VAR_INT,Say::style,ByteBufCodecs.VAR_INT,Say::ticks,Say::new);
        public Type<Say> type(){return TYPE;}
    }
    record Click(int token) implements CustomPacketPayload{
        static final Type<Click> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","origin_bubble_click"));
        static final StreamCodec<ByteBuf,Click> CODEC=ByteBufCodecs.VAR_INT.map(Click::new,Click::token);
        public Type<Click> type(){return TYPE;}
    }
    @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
    static final class Wire {
        @SubscribeEvent static void register(RegisterPayloadHandlersEvent e){
            var wire=e.registrar("1").optional();
            wire.playToClient(Say.TYPE,Say.CODEC,(p,c)->c.enqueueWork(()->OriginSpeechClient.show(p)));
            wire.playToServer(Click.TYPE,Click.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer player)click(player,p.token);}));
        }
    }
}
