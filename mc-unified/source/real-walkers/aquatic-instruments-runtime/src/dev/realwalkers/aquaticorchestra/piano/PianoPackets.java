package dev.realwalkers.aquaticorchestra.piano;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class PianoPackets {
    private static ResourceLocation id(String s){return ResourceLocation.fromNamespaceAndPath("aquaticorchestra",s);}
    public static volatile Stage clientStage;
    public record Stage(int nonce,int instrument,long at,int yaw) implements CustomPacketPayload {
        public static final Type<Stage> TYPE=new Type<>(id("piano_stage"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Stage> CODEC=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,Stage::nonce,ByteBufCodecs.VAR_INT,Stage::instrument,
            ByteBufCodecs.VAR_LONG,Stage::at,ByteBufCodecs.VAR_INT,Stage::yaw,Stage::new);
        @Override public Type<Stage> type(){return TYPE;}
        public boolean free(){return instrument>=2;}
        public int kind(){return instrument&1;}
    }
    public record Aim(int nonce,int target,int buttons) implements CustomPacketPayload {
        public static final Type<Aim> TYPE=new Type<>(id("piano_aim"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Aim> CODEC=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,Aim::nonce,ByteBufCodecs.VAR_INT,Aim::target,
            ByteBufCodecs.VAR_INT,Aim::buttons,Aim::new);
        @Override public Type<Aim> type(){return TYPE;}
    }
    public record Key(int nonce,int note,int lookYaw,int lookPitch) implements CustomPacketPayload {
        public static final Type<Key> TYPE=new Type<>(id("piano_direct_key"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Key> CODEC=StreamCodec.composite(
            ByteBufCodecs.VAR_INT,Key::nonce,ByteBufCodecs.VAR_INT,Key::note,
            ByteBufCodecs.VAR_INT,Key::lookYaw,ByteBufCodecs.VAR_INT,Key::lookPitch,Key::new);
        @Override public Type<Key> type(){return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent e) {
        var r=e.registrar("keyboard-2");
        r.playToClient(Stage.TYPE,Stage.CODEC,(p,ctx)->ctx.enqueueWork(()->clientStage=p.instrument()<0?null:p));
        r.playToServer(Aim.TYPE,Aim.CODEC,(p,ctx)->ctx.enqueueWork(()->{
            if(ctx.player() instanceof ServerPlayer player) PianoSession.input(player,p);
        }));
        r.playToServer(Key.TYPE,Key.CODEC,(p,ctx)->ctx.enqueueWork(()->{
            if(ctx.player() instanceof ServerPlayer player) PianoSession.direct(player,p);
        }));
    }
    private PianoPackets(){}
}
