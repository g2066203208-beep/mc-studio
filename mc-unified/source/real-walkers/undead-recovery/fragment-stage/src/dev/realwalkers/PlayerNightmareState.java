package dev.realwalkers;

import java.util.*;
import com.mojang.brigadier.arguments.BoolArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.*;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Opt-in player form, persisted and broadcast with an undisplayed scoreboard objective. */
@EventBusSubscriber(modid="realwalkers")
public final class PlayerNightmareState {
    private static final String KEY="rw_nightmare_form";
    private static final Set<net.minecraft.server.network.ServerGamePacketListenerImpl> SENT=Collections.newSetFromMap(new WeakHashMap<>());
    private static ScoreHolder holder(Player p){return ScoreHolder.forNameOnly(p.getUUID().toString());}
    public static boolean active(Player p){return rank(p)==4;}
    public static int rank(Player p){
        var o=p.getScoreboard().getObjective(KEY);
        if(o==null)return 0;var n=p.getScoreboard().getPlayerScoreInfo(holder(p),o);
        return n==null?0:n.value();
    }
    private static Objective objective(Scoreboard b){
        var o=b.getObjective(KEY);
        return o!=null?o:b.addObjective(KEY,ObjectiveCriteria.DUMMY,Component.literal("Nightmare form"),
            ObjectiveCriteria.RenderType.INTEGER,false,null);
    }
    private static void notify(ServerPlayer observer,Player target){
        var o=objective(observer.getScoreboard());
        if(SENT.add(observer.connection))observer.connection.send(new ClientboundSetObjectivePacket(o,ClientboundSetObjectivePacket.METHOD_ADD));
        observer.connection.send(new ClientboundSetScorePacket(holder(target).getScoreboardName(),KEY,rank(target),Optional.empty(),Optional.empty()));
    }
    static void clearPreview(ServerPlayer p){
        if(rank(p)==0)return;
        p.getScoreboard().resetSinglePlayerScore(holder(p),objective(p.getScoreboard()));
        for(var observer:p.server.getPlayerList().getPlayers())notify(observer,p);
    }
    @SubscribeEvent public static void cmd(RegisterCommandsEvent e){
        form(e,"nightmareform",4);form(e,"ferrymanform",5);form(e,"reaperform",6);
    }
    private static void form(RegisterCommandsEvent e,String name,int rank){
        e.getDispatcher().register(Commands.literal(name).requires(s->s.hasPermission(2))
            .then(Commands.argument("player",EntityArgument.player()).then(Commands.argument("enabled",BoolArgumentType.bool())
            .executes(c->{
                var p=EntityArgument.getPlayer(c,"player");var b=p.getScoreboard();var o=objective(b);
                if(BoolArgumentType.getBool(c,"enabled"))b.getOrCreatePlayerScore(holder(p),o).set(rank);
                else if(rank(p)==rank)b.resetSinglePlayerScore(holder(p),o);
                for(var observer:p.server.getPlayerList().getPlayers())notify(observer,p);
                return 1;
            }))));
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent e){
        if(e.getEntity() instanceof ServerPlayer p){
            for(var q:p.server.getPlayerList().getPlayers()){notify(q,p);if(q!=p)notify(p,q);}
        }
    }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking e){
        if(e.getEntity() instanceof ServerPlayer a&&e.getTarget() instanceof ServerPlayer p)notify(a,p);
    }
}
