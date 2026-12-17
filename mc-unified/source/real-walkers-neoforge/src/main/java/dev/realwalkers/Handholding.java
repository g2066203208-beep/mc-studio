package dev.realwalkers;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Opt-in sessions. No coordinate teleports and never steers a player. */
@EventBusSubscriber(modid="realwalkers")
public final class Handholding {
    private record Invitation(ServerPlayer sender,long expires) {}
    private record Pair(LivingEntity lead,LivingEntity companion,int side) {}
    private static final class State {
        final Map<UUID, Invitation> invites=new HashMap<>();
        final Map<UUID, Pair> pairs=new HashMap<>();
    }
    private static final Map<MinecraftServer,State> STATES=new WeakHashMap<>();
    private static State state(MinecraftServer s) { return STATES.computeIfAbsent(s,k->new State()); }
    private Handholding() {}

    @EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent e) {
            e.registrar("1").optional().playToClient(Pose.TYPE,Pose.CODEC,
                (pose,ctx)->ctx.enqueueWork(()->HandholdingPose.receive(pose)));
        }
    }

    @SubscribeEvent public static void commands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("godonehands")
            .then(Commands.literal("invite").then(Commands.argument("partner",UuidArgument.uuid())
                .executes(c->{
                    var p=c.getSource().getPlayerOrException();
                    var entity=p.serverLevel().getEntity(UuidArgument.getUuid(c,"partner"));
                    return invite(p,entity instanceof LivingEntity partner?partner:null);
                })))
            .then(Commands.literal("inviteplayer").then(Commands.argument("name",com.mojang.brigadier.arguments.StringArgumentType.word())
                .suggests((c,b)->net.minecraft.commands.SharedSuggestionProvider.suggest(c.getSource().getOnlinePlayerNames(),b))
                .executes(c->{
                    var p=c.getSource().getPlayerOrException();
                    return invite(p,p.server.getPlayerList().getPlayerByName(
                        com.mojang.brigadier.arguments.StringArgumentType.getString(c,"name")));
                })))
            .then(Commands.literal("accept").executes(c->{
                var p=c.getSource().getPlayerOrException();
                var invitation=state(p.server).invites.remove(p.getUUID());
                if(!human(p)||invitation==null||!human(invitation.sender())
                    ||invitation.expires()<p.serverLevel().getGameTime()
                    ||!canStart(invitation.sender(),p)||!pair(invitation.sender(),p))
                    return result(p,false,"No valid nearby invitation.");
                invitation.sender().sendSystemMessage(Component.literal("Invitation accepted. /godonehands release to let go."));
                return result(p,true,"Walk side by side. Your controls are unchanged.");
            }))
            .then(Commands.literal("release").executes(c->{
                var p=c.getSource().getPlayerOrException();
                var s=state(p.server);
                s.invites.remove(p.getUUID());
                s.invites.values().removeIf(i->i.sender()==p);
                Pair pair=s.pairs.get(p.getUUID()); if(pair!=null)end(s,pair);
                return result(p,true,"Handholding and pending invitations released.");
            }))
            .then(Commands.literal("npc").requires(c->c.hasPermission(2))
                .then(Commands.argument("leader",EntityArgument.entity())
                .then(Commands.argument("companion",EntityArgument.entity()).executes(c->{
                    var a=EntityArgument.getEntity(c,"leader"); var b=EntityArgument.getEntity(c,"companion");
                    if(a instanceof Walker lead && b instanceof Walker follower && willing(lead) && willing(follower)
                       && Social.plan(lead,follower).relation()==Social.Relation.WARM
                       && canStart(lead,follower) && pair(lead,follower)) return 1;
                    c.getSource().sendFailure(Component.literal("Two nearby friendly, willing, available Walkers required."));
                    return 0;
                })))));
    }

    private static int invite(ServerPlayer p,LivingEntity other) {
        if(!human(p)||other==null||!canStart(p,other))
            return result(p,false,"Choose a nearby available player or Godone NPC.");
        if(other instanceof ServerPlayer target && human(target)) {
            State s=state(p.server);
            if(s.pairs.containsKey(p.getUUID())||s.pairs.containsKey(target.getUUID())
                ||s.invites.containsKey(target.getUUID())||s.invites.values().stream().anyMatch(i->i.sender()==p))
                return result(p,false,"Someone is already paired or has a pending invitation.");
            s.invites.put(target.getUUID(),new Invitation(p,p.serverLevel().getGameTime()+300));
            target.sendSystemMessage(Component.literal(p.getName().getString()+
                " invites you to hold hands. /godonehands accept or /godonehands release"));
            return result(p,true,"Invitation sent; waiting for consent.");
        }
        if(other instanceof Walker w && willing(w) && pair(p,w))
            return result(p,true,"Walking together. /godonehands release to let go.");
        return result(p,false,"That NPC is not available to walk together.");
    }

    private static boolean human(ServerPlayer p) { return !(p instanceof FakePlayer)&&!p.isSpectator(); }
    private static boolean willing(Walker n) {
        return n.social.temperament==Social.Temperament.FRIENDLY && !n.isNoAi()
            && !n.greetingActive() && !n.isDuelParticipant() && n.getTarget()==null;
    }
    private static boolean mobile(LivingEntity a) {
        return a.isAlive() && !a.isRemoved() && !a.isPassenger() && !a.isSleeping() && !a.isInWater()
            && !a.isFallFlying() && (!(a instanceof Walker n)||willing(n))
            && (!(a instanceof ServerPlayer p)||human(p));
    }
    private static boolean canStart(LivingEntity a,LivingEntity b) {
        return a!=b && a.level()==b.level() && a.distanceToSqr(b)<=4
            && a.hasLineOfSight(b)&&mobile(a)&&mobile(b);
    }
    private static Vec3 lateral(LivingEntity a) {
        Vec3 f=Vec3.directionFromRotation(0,a.getYRot()); return new Vec3(-f.z,0,f.x);
    }
    private static boolean pair(LivingEntity a,LivingEntity b) {
        if(!(a.level() instanceof ServerLevel level))return false;
        var state=state(level.getServer());
        if(state.pairs.size()>=128||state.pairs.containsKey(a.getUUID())||state.pairs.containsKey(b.getUUID()))return false;
        var p=new Pair(a,b,b.position().subtract(a.position()).dot(lateral(a))>=0?1:-1);
        state.pairs.put(a.getUUID(),p);state.pairs.put(b.getUUID(),p);
        if(b instanceof Walker w&&!RoadTravelers.ownsMotion(w))w.getNavigation().stop();
        return true;
    }
    private static int result(ServerPlayer p,boolean yes,String message) {
        p.sendSystemMessage(Component.literal(message));return yes?1:0;
    }
    private static void end(State s,Pair p) {
        s.pairs.remove(p.lead().getUUID(),p);s.pairs.remove(p.companion().getUUID(),p);
        if(p.companion() instanceof Walker w&&!RoadTravelers.ownsMotion(w)&&!w.isRemoved())w.getNavigation().stop();
    }

    static boolean startGuided(Walker guide,ServerPlayer visitor) {
        return human(visitor)&&willing(guide)&&canStart(guide,visitor)&&pair(guide,visitor);
    }
    static boolean guided(Walker guide,ServerPlayer visitor) {
        var s=STATES.get(visitor.getServer());var p=s==null?null:s.pairs.get(visitor.getUUID());
        return p!=null&&p.lead()==guide&&p.companion()==visitor;
    }
    static void releaseGuided(Walker guide,ServerPlayer visitor) {
        var s=STATES.get(visitor.getServer());var p=s==null?null:s.pairs.get(visitor.getUUID());
        if(p!=null&&p.lead()==guide&&p.companion()==visitor)end(s,p);
    }
    public static boolean active(Walker w) {
        if (!(w.level() instanceof ServerLevel level))return false;
        var s=STATES.get(level.getServer());return s!=null&&s.pairs.containsKey(w.getUUID());
    }

    /** Traffic always wins; road-travel actors are pose only and never accept a competing steering command. */
    public static boolean ownsFollowerMotion(Walker w) {
        if(!(w.level() instanceof ServerLevel level)||RoadTravelers.ownsMotion(w))return false;
        State s=STATES.get(level.getServer()); if(s==null)return false;
        Pair p=s.pairs.get(w.getUUID());
        return p!=null && p.companion()==w && mobile(w);
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post e) {
        var server=e.getServer(); var s=STATES.get(server); if(s==null)return;
        s.invites.entrySet().removeIf(x->{
            var i=x.getValue();return i.sender().serverLevel().getGameTime()>i.expires()
                || server.getPlayerList().getPlayer(i.sender().getUUID())!=i.sender()
                || server.getPlayerList().getPlayer(x.getKey())==null;
        });
        if(server.getTickCount()%5!=0)return;
        var seen=java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Pair,Boolean>());
        for(Pair p:List.copyOf(s.pairs.values())) {
            if(!seen.add(p))continue;
            LivingEntity a=p.lead(),b=p.companion();
            if(s.pairs.get(a.getUUID())!=p || s.pairs.get(b.getUUID())!=p)continue;
            if(!mobile(a)||!mobile(b)||a.level()!=b.level()||a.distanceToSqr(b)>9||!a.hasLineOfSight(b)
                ||a.isSprinting()||b.isSprinting()||a.isShiftKeyDown()||b.isShiftKeyDown()) {end(s,p);continue;}
            if(b instanceof Walker w && ownsFollowerMotion(w)) {
                Vec3 target=a.position().add(lateral(a).scale(.77*p.side()));
                BlockPos block=BlockPos.containing(target);
                if(w.onGround() && level(w).hasChunkAt(block) && w.position().distanceToSqr(target)>.25
                    && Math.abs(w.getY()-target.y)<1.2) {
                    var navigation=w.getNavigation();
                    var path=navigation.createPath(block,0);
                    if(path!=null&&path.canReach())navigation.moveTo(path,.78);
                    else navigation.stop();
                } else w.getNavigation().stop();
            }
            publish(p);
        }
    }

    @SubscribeEvent public static void stopping(ServerStoppingEvent e) {
        STATES.remove(e.getServer());
    }

    private static ServerLevel level(LivingEntity e) { return (ServerLevel)e.level(); }
    private static void publish(Pair p) {
        var a=p.lead();var b=p.companion(); var level=level(a);
        // No floating arms when crossing single-file, walking apart, or at different heights.
        if(a.distanceToSqr(b)>2.25 || Math.abs(a.getY()-b.getY())>.55)return;
        for(var viewer:level.players()) if(viewer.distanceToSqr(a)<=1024
            && NetworkRegistry.hasChannel(viewer.connection,Pose.TYPE.id()))
            PacketDistributor.sendToPlayer(viewer,new Pose(a.getUUID(),b.getUUID(),level.dimension().location()));
    }

    public record Pose(UUID leader,UUID companion,ResourceLocation dimension) implements CustomPacketPayload {
        static final Type<Pose> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("realwalkers","hands_pose"));
        static final StreamCodec<RegistryFriendlyByteBuf,Pose> CODEC=StreamCodec.of(
            (buf,p)->{buf.writeUUID(p.leader);buf.writeUUID(p.companion);buf.writeResourceLocation(p.dimension);},
            buf->new Pose(buf.readUUID(),buf.readUUID(),buf.readResourceLocation()));
        @Override public Type<Pose> type(){return TYPE;}
    }
}
