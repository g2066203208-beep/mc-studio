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

@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
public record DivineProposalPacket(String key,String detail,boolean admissible) implements CustomPacketPayload {
    public static final Type<DivineProposalPacket> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","council_proposal_review"));
    private static final StreamCodec<ByteBuf,DivineProposalPacket> CODEC=StreamCodec.composite(
        ByteBufCodecs.stringUtf8(256),DivineProposalPacket::key,ByteBufCodecs.stringUtf8(2500),DivineProposalPacket::detail,
        ByteBufCodecs.BOOL,DivineProposalPacket::admissible,DivineProposalPacket::new);
    @Override public Type<DivineProposalPacket> type(){return TYPE;}
    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent e){
        e.registrar("1").optional().playToClient(TYPE,CODEC,(p,c)->c.enqueueWork(()->DivineProposalScreen.receive(p)));
    }
    static boolean send(ServerPlayer p,DivineProposalPacket data){
        if(!NetworkRegistry.hasChannel(p.connection,TYPE.id()))return false;
        PacketDistributor.sendToPlayer(p,data);return true;
    }
}
