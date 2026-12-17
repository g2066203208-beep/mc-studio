package dev.realwalkers;

import io.netty.buffer.ByteBuf;
import java.util.*;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Server-to-reader snapshot; no commands, clickable text or inventory/book editing. */
@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
public record DivineStatuteBookPacket(List<String> pages) implements CustomPacketPayload {
    static final Type<DivineStatuteBookPacket> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","divine_statute_book"));
    static final StreamCodec<ByteBuf,DivineStatuteBookPacket> CODEC=ByteBufCodecs.stringUtf8(256)
        .apply(ByteBufCodecs.list(2*DivineLawCouncil.MAX_LAWS+3)).map(DivineStatuteBookPacket::new,DivineStatuteBookPacket::pages);
    @Override public Type<DivineStatuteBookPacket> type(){return TYPE;}
    public DivineStatuteBookPacket{pages=List.copyOf(pages);}
    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent e){
        e.registrar("1").optional().playToClient(TYPE,CODEC,
            (payload,ctx)->ctx.enqueueWork(()->DivineStatuteBookReader.show(payload.pages)));
    }
    static boolean send(ServerPlayer player,List<String> pages){
        if(!NetworkRegistry.hasChannel(player.connection,TYPE.id()))return false;
        PacketDistributor.sendToPlayer(player,new DivineStatuteBookPacket(pages));
        return true;
    }
}
