package dev.realwalkers;

import angelgate.Gate;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Cosmetic rank only. A hidden, persisted vanilla score avoids a new network protocol. */
@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.GAME)
public final class AngelPlayerRanks {
    private static final String NAME="rw_angel_rank_v1";
    private static final Set<net.minecraft.server.network.ServerGamePacketListenerImpl> ANNOUNCED=Collections.newSetFromMap(new WeakHashMap<>());
    private AngelPlayerRanks(){}
    public static int wings(Player player){
        int raw=rank(player,objective(player.getScoreboard(),false));
        return raw>=1&&raw<=6?raw:Gate.angel(player)?2:0;
    }
    private static ScoreHolder holder(Player p){return ScoreHolder.forNameOnly(p.getUUID().toString());}
    private static int rank(Player p,Objective objective){
        if(objective==null)return 0;
        var score=p.getScoreboard().getPlayerScoreInfo(holder(p),objective);
        return score==null?0:score.value();
    }
    private static Objective objective(Scoreboard score,boolean create){
        Objective o=score.getObjective(NAME);
        return o!=null||!create?o:score.addObjective(NAME,ObjectiveCriteria.DUMMY,
            Component.literal("Real Walkers angel rank"),ObjectiveCriteria.RenderType.INTEGER,false,null);
    }
    private static void send(ServerPlayer observer,Player subject){
        var objective=objective(observer.getScoreboard(),true);
        if(ANNOUNCED.add(observer.connection))
            observer.connection.send(new ClientboundSetObjectivePacket(objective,ClientboundSetObjectivePacket.METHOD_ADD));
        observer.connection.send(new ClientboundSetScorePacket(holder(subject).getScoreboardName(),NAME,rank(subject,objective),
            Optional.empty(),Optional.empty()));
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent event){
        event.getDispatcher().register(Commands.literal("angelrank").requires(s->s.hasPermission(2))
            .then(Commands.argument("player",EntityArgument.player())
                .then(Commands.argument("rank",IntegerArgumentType.integer(0,6)).executes(c->{
                    ServerPlayer player=EntityArgument.getPlayer(c,"player");
                    int value=IntegerArgumentType.getInteger(c,"rank");
                    var score=player.getScoreboard();
                    var objective=objective(score,true);
                    if(value==0)score.resetSinglePlayerScore(holder(player),objective);
                    else score.getOrCreatePlayerScore(holder(player),objective).set(value);
                    for(ServerPlayer observer:c.getSource().getServer().getPlayerList().getPlayers())send(observer,player);
                    c.getSource().sendSuccess(()->Component.literal(value==0
                        ?"Angel cosmetic rank reset to faction default.":"Angel cosmetic rank set to "+value+"."),true);
                    return 1;
                }))));
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event){
        if(event.getEntity() instanceof ServerPlayer self){
            for(ServerPlayer subject:self.server.getPlayerList().getPlayers())send(self,subject);
            send(self,self);
        }
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event){
        if(event.getEntity() instanceof ServerPlayer self){
            // Same vanilla play connection and client scoreboard survive respawn.
            // Announce once per play connection, independent of ServerPlayer instance.
            for(ServerPlayer subject:self.server.getPlayerList().getPlayers())send(self,subject);
        }
    }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event){
        if(event.getEntity() instanceof ServerPlayer observer && event.getTarget() instanceof ServerPlayer subject)send(observer,subject);
    }
}
