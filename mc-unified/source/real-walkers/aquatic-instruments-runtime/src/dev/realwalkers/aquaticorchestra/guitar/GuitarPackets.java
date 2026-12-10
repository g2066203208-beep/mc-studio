package dev.realwalkers.aquaticorchestra.guitar;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class GuitarPackets {
    private static ResourceLocation id(String s){return ResourceLocation.fromNamespaceAndPath("aquaticorchestra",s);}
    public static volatile Stage clientStage;
    public record Stage(int nonce,int instrument,long at,int yaw) implements CustomPacketPayload {
        public static final Type<Stage> TYPE=new Type<>(id("guitar_stage"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Stage> CODEC=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,Stage::nonce,ByteBufCodecs.VAR_INT,Stage::instrument,
            ByteBufCodecs.VAR_LONG,Stage::at,ByteBufCodecs.VAR_INT,Stage::yaw,Stage::new);
        @Override public Type<Stage> type(){return TYPE;}
    }
    public record Aim(int nonce,int lane) implements CustomPacketPayload {
        public static final Type<Aim> TYPE=new Type<>(id("guitar_aim"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Aim> CODEC=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,Aim::nonce,ByteBufCodecs.VAR_INT,Aim::lane,Aim::new);
        @Override public Type<Aim> type(){return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        var r=event.registrar("guitar-1");
        r.playToClient(Stage.TYPE,Stage.CODEC,(p,ctx)->ctx.enqueueWork(()->clientStage=p.instrument()<0?null:p));
        r.playToServer(Aim.TYPE,Aim.CODEC,(p,ctx)->ctx.enqueueWork(()->{
            if(ctx.player() instanceof ServerPlayer player) GuitarSession.input(player,p);
        }));
    }
    private GuitarPackets(){}
}
