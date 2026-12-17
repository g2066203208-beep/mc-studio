package dev.realwalkers;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Private S2C meeting notice. No command, chat broadcast, achievement or persistent achievement changes. */
@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
public record DivineNoticePacket(int ticks) implements CustomPacketPayload {
    static final Type<DivineNoticePacket> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","divine_council_notice"));
    static final StreamCodec<ByteBuf,DivineNoticePacket> CODEC=ByteBufCodecs.VAR_INT.map(DivineNoticePacket::new,DivineNoticePacket::ticks);
    public DivineNoticePacket {ticks=Math.clamp(ticks,0,1200);}
    @Override public Type<DivineNoticePacket> type(){return TYPE;}
    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent e){
        e.registrar("1").optional().playToClient(TYPE,CODEC,
            (payload,ctx)->ctx.enqueueWork(()->DivineNoticeClient.show(payload.ticks)));
    }
    static boolean send(ServerPlayer player,long ticks){
        if(!NetworkRegistry.hasChannel(player.connection,TYPE.id()))return false;
        PacketDistributor.sendToPlayer(player,new DivineNoticePacket((int)Math.clamp(ticks,0,1200)));
        return true;
    }
}
