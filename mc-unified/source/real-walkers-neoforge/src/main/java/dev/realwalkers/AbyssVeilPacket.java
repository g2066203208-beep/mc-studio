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
public record AbyssVeilPacket(int stage) implements CustomPacketPayload {
 static final int OPEN=1,FIRST=2,RETURN=3,REVEAL=4,CANCEL=5,TITLE=6,LAND=7,FALL_AGAIN=8;
 static final Type<AbyssVeilPacket> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","abyss_veil"));
 static final StreamCodec<ByteBuf,AbyssVeilPacket> CODEC=ByteBufCodecs.VAR_INT.map(AbyssVeilPacket::new,AbyssVeilPacket::stage);
 @Override public Type<AbyssVeilPacket> type(){return TYPE;}
 @SubscribeEvent public static void register(RegisterPayloadHandlersEvent e){
  e.registrar("1").optional().playToClient(TYPE,CODEC,(p,ctx)->ctx.enqueueWork(()->AbyssVeilClient.receive(p.stage)));
 }
 static void send(ServerPlayer p,int stage){
  if(NetworkRegistry.hasChannel(p.connection,TYPE.id()))PacketDistributor.sendToPlayer(p,new AbyssVeilPacket(stage));
 }
}
