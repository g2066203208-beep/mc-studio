package dev.realwalkers.aquaticdrums;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class DrumInput {
    static volatile boolean clientKit;
    private static ResourceLocation id(String name){return ResourceLocation.fromNamespaceAndPath(AquaticDrums.ID,name);}
    record Hand(int channel,int action,int target) implements CustomPacketPayload {
        static final Type<Hand> TYPE=new Type<>(id("hand"));
        static final StreamCodec<RegistryFriendlyByteBuf,Hand> CODEC=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,Hand::channel,ByteBufCodecs.VAR_INT,Hand::action,
            ByteBufCodecs.VAR_INT,Hand::target,Hand::new);
        @Override public Type<Hand> type(){return TYPE;}
    }
    record Stage(boolean active) implements CustomPacketPayload {
        static final Type<Stage> TYPE=new Type<>(id("stage"));
        static final StreamCodec<RegistryFriendlyByteBuf,Stage> CODEC=StreamCodec.composite(
            ByteBufCodecs.BOOL,Stage::active,Stage::new);
        @Override public Type<Stage> type(){return TYPE;}
    }
    static void register(RegisterPayloadHandlersEvent e){
        var r=e.registrar("1");
        r.playToServer(Hand.TYPE,Hand.CODEC,(packet,ctx)->{
            if(ctx.player() instanceof ServerPlayer p)ctx.enqueueWork(()->DrumSummonRhythm.handle(p,packet));
        });
        r.playToClient(Stage.TYPE,Stage.CODEC,(packet,ctx)->ctx.enqueueWork(()->clientKit=packet.active()));
    }
}
