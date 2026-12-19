package dev.realwalkers;

import com.mojang.brigadier.arguments.StringArgumentType;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@EventBusSubscriber(modid="realwalkers")
public final class CharacterLineageAccess {
    private static final String KEY="GodoneLineage";
    private static final ResourceLocation SIZE=ResourceLocation.fromNamespaceAndPath("realwalkers","lineage_scale");
    private CharacterLineageAccess(){}
    public static CharacterLineage read(Entity actor){
        if(actor instanceof Walker w)return w.lineage();
        if(actor instanceof ServerPlayer p)return CharacterLineage.byId(p.getPersistentData().getCompound("PlayerPersisted").getString(KEY));
        return CharacterLineage.UNSET;
    }
    static void applyScale(LivingEntity actor,CharacterLineage value){
        LineageTraits.apply(actor,value);
        var scale=actor.getAttribute(Attributes.SCALE);
        if(scale==null)return;
        var last=scale.getModifier(SIZE);
        double amount=value.bodyScale()-1;
        if(amount==0&&last==null||last!=null&&last.amount()==amount)return;
        scale.removeModifier(SIZE);
        if(amount!=0)scale.addOrUpdateTransientModifier(new AttributeModifier(SIZE,amount,
            AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        actor.refreshDimensions();
    }
    private static void set(ServerPlayer p,CharacterLineage value){
        var n=p.getPersistentData().getCompound("PlayerPersisted");
        if(value==CharacterLineage.UNSET)n.remove(KEY);else n.putString(KEY,value.id());
        p.getPersistentData().put("PlayerPersisted",n);
        applyScale(p,value);
        for(var viewer:p.serverLevel().players())send(viewer,p,value);
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent e){
        var root=Commands.literal("godone_lineage").executes(c->{
            var player=c.getSource().getPlayerOrException();
            c.getSource().sendSuccess(()->Component.literal("当前种族："+read(player).title()),false);return 1;
        });
        root.then(Commands.literal("set").requires(src->src.hasPermission(2))
            .then(Commands.argument("actor",EntityArgument.entity())
                .then(Commands.argument("lineage",StringArgumentType.word())
                    .suggests((c,b)->SharedSuggestionProvider.suggest(java.util.Arrays.stream(CharacterLineage.values())
                        .map(v->v==CharacterLineage.UNSET?"unset":v.id()),b))
                    .executes(c->{
                        var actor=EntityArgument.getEntity(c,"actor");var id=StringArgumentType.getString(c,"lineage");
                        var value=CharacterLineage.byId(id);
                        if(value==CharacterLineage.UNSET&&!id.equals("unset")){
                            c.getSource().sendFailure(Component.literal("未知种族："+id));return 0;
                        }
                        if(actor instanceof Walker npc)npc.setLineage(value);
                        else if(actor instanceof ServerPlayer player)set(player,value);
                        else{c.getSource().sendFailure(Component.literal("只支持玩家或 Godone 居民。"));return 0;}
                        c.getSource().sendSuccess(()->Component.literal(actor.getName().getString()+"的种族："+value.title()),false);return 1;
                    }))));
        e.getDispatcher().register(root);
    }
    @SubscribeEvent public static void track(PlayerEvent.StartTracking e){
        if(e.getEntity() instanceof ServerPlayer viewer&&e.getTarget() instanceof ServerPlayer subject)send(viewer,subject,read(subject));
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e){
        if(e.getEntity() instanceof ServerPlayer p){var v=read(p);applyScale(p,v);send(p,p,v);}
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent e){
        if(e.getEntity() instanceof ServerPlayer p){var v=read(p);applyScale(p,v);send(p,p,v);}
    }
    private static void send(ServerPlayer viewer,ServerPlayer subject,CharacterLineage value){
        if(viewer.connection!=null&&NetworkRegistry.hasChannel(viewer.connection,Sync.TYPE.id()))
            PacketDistributor.sendToPlayer(viewer,new Sync(subject.getUUID(),value.id()));
    }
    @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
    static final class Networking {
        @SubscribeEvent static void register(RegisterPayloadHandlersEvent e){
            e.registrar("1").optional().playToClient(Sync.TYPE,Sync.CODEC,
                (packet,ctx)->ctx.enqueueWork(()->LineageClient.accept(packet)));
        }
    }
    record Sync(UUID actor,String id) implements CustomPacketPayload{
        static final Type<Sync> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","character_lineage"));
        static final StreamCodec<ByteBuf,Sync> CODEC=StreamCodec.composite(UUIDUtil.STREAM_CODEC,Sync::actor,
            ByteBufCodecs.stringUtf8(24),Sync::id,Sync::new);
        @Override public Type<Sync> type(){return TYPE;}
    }
}
