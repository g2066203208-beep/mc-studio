package dev.realwalkers;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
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
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraft.world.scores.criteria.ObjectiveCriteria.RenderType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;

@EventBusSubscriber(
   modid = "realwalkers"
)
public final class PlayerNightmareState {
   private static final String KEY = "rw_nightmare_form";
   private static final Set<ServerGamePacketListenerImpl> SENT = Collections.newSetFromMap(new WeakHashMap<>());

   private static ScoreHolder holder(Player var0) {
      return ScoreHolder.forNameOnly(var0.getUUID().toString());
   }

   public static boolean active(Player var0) {
      return rank(var0) == 4;
   }

   public static int rank(Player var0) {
      Objective var1 = var0.getScoreboard().getObjective("rw_nightmare_form");
      if (var1 == null) {
         return 0;
      } else {
         ReadOnlyScoreInfo var2 = var0.getScoreboard().getPlayerScoreInfo(holder(var0), var1);
         return var2 == null ? 0 : var2.value();
      }
   }

   private static Objective objective(Scoreboard var0) {
      Objective var1 = var0.getObjective("rw_nightmare_form");
      return var1 != null
         ? var1
         : var0.addObjective("rw_nightmare_form", ObjectiveCriteria.DUMMY, Component.literal("Nightmare form"), RenderType.INTEGER, false, null);
   }

   private static void notify(ServerPlayer var0, Player var1) {
      Objective var2 = objective(var0.getScoreboard());
      if (SENT.add(var0.connection)) {
         var0.connection.send(new ClientboundSetObjectivePacket(var2, 0));
      }

      var0.connection
         .send(new ClientboundSetScorePacket(holder(var1).getScoreboardName(), "rw_nightmare_form", rank(var1), Optional.empty(), Optional.empty()));
   }

   static void clearPreview(ServerPlayer var0) {
      if (rank(var0) != 0) {
         var0.getScoreboard().resetSinglePlayerScore(holder(var0), objective(var0.getScoreboard()));

         for (ServerPlayer var2 : var0.server.getPlayerList().getPlayers()) {
            notify(var2, var0);
         }
      }
   }

   @SubscribeEvent
   public static void cmd(RegisterCommandsEvent var0) {
      form(var0, "nightmareform", 4);
      form(var0, "ferrymanform", 5);
      form(var0, "reaperform", 6);
   }

   private static void form(RegisterCommandsEvent var0, String var1, int var2) {
      var0.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(var1).requires(var0x -> var0x.hasPermission(2)))
               .then(Commands.argument("player", EntityArgument.player()).then(Commands.argument("enabled", BoolArgumentType.bool()).executes(var1x -> {
                  ServerPlayer var2x = EntityArgument.getPlayer(var1x, "player");
                  Scoreboard var3 = var2x.getScoreboard();
                  Objective var4 = objective(var3);
                  if (BoolArgumentType.getBool(var1x, "enabled")) {
                     var3.getOrCreatePlayerScore(holder(var2x), var4).set(var2);
                  } else if (rank(var2x) == var2) {
                     var3.resetSinglePlayerScore(holder(var2x), var4);
                  }

                  for (ServerPlayer var6 : var2x.server.getPlayerList().getPlayers()) {
                     notify(var6, var2x);
                  }

                  return 1;
               })))
         );
   }

   @SubscribeEvent
   public static void login(PlayerLoggedInEvent var0) {
      if (var0.getEntity() instanceof ServerPlayer var1) {
         for (ServerPlayer var3 : var1.server.getPlayerList().getPlayers()) {
            notify(var3, var1);
            if (var3 != var1) {
               notify(var1, var3);
            }
         }
      }
   }

   @SubscribeEvent
   public static void tracking(StartTracking var0) {
      if (var0.getEntity() instanceof ServerPlayer var1 && var0.getTarget() instanceof ServerPlayer var2) {
         notify(var1, var2);
      }
   }
}
