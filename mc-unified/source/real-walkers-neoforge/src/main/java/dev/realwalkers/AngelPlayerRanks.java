package dev.realwalkers;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.logging.LogUtils;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraft.world.scores.criteria.ObjectiveCriteria.RenderType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.StartTracking;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;

@EventBusSubscriber(
   modid = "realwalkers",
   bus = Bus.GAME
)
public final class AngelPlayerRanks {
   private static final String NAME = "rw_angel_rank_v1";
   private static final Set<ServerGamePacketListenerImpl> ANNOUNCED = Collections.newSetFromMap(new WeakHashMap<>());
   private static final String FLIGHT_OWNED = "rw_angel_flight_owned";
   private static final boolean TRACE = Boolean.getBoolean("realwalkers.angel.traceSurvival");

   private AngelPlayerRanks() {
   }

   public static boolean angelForm(Player var0) {
      return effectiveWings(var0) > 0;
   }

   static int effectiveWings(Player var0) {
      return !RobotBody.active(var0) && PlayerNightmareState.rank(var0) <= 0 ? Math.max(0, Math.min(6, rawRank(var0))) : 0;
   }

   static boolean wingFlight(int var0) {
      return var0 >= 2;
   }

   public static boolean innateElytra(LivingEntity var0) {
      if (var0 instanceof Player var1 && effectiveWings(var1) == 1) {
         return true;
      }

      return false;
   }

   @SubscribeEvent
   public static void fall(LivingFallEvent var0) {
      if (var0.getEntity() instanceof ServerPlayer var1 && angelForm(var1)) {
         var0.setDamageMultiplier(0.0F);
         if (TRACE) {
            LogUtils.getLogger().info("Angel form fall blocked: distance={}", var0.getDistance());
         }
      }
   }

   private static void syncFlight(ServerPlayer var0, boolean var1) {
      Abilities var2 = var0.getAbilities();
      if (var1) {
         if (!var2.mayfly) {
            var0.addTag("rw_angel_flight_owned");
            var2.mayfly = true;
            var0.onUpdateAbilities();
            if (TRACE) {
               LogUtils.getLogger().info("Angel flight granted to {}", var0.getGameProfile().getName());
            }
         }
      } else if (var0.removeTag("rw_angel_flight_owned") && !var0.isCreative() && !var0.isSpectator()) {
         var2.mayfly = false;
         var2.flying = false;
         var0.onUpdateAbilities();
         if (TRACE) {
            LogUtils.getLogger().info("Angel flight restored to survival for {}", var0.getGameProfile().getName());
         }
      }
   }

   @SubscribeEvent
   public static void survival(Post var0) {
      if (var0.getEntity() instanceof ServerPlayer var1) {
         int var4 = effectiveWings(var1);
         syncFlight(var1, wingFlight(var4));
         if (var4 != 0) {
            if (var1.getHealth() < var1.getMaxHealth() && !var1.isDeadOrDying()) {
               var1.setHealth(var1.getMaxHealth());
            }

            if (var1.getAirSupply() < var1.getMaxAirSupply()) {
               var1.setAirSupply(var1.getMaxAirSupply());
            }

            if (var1.getTicksFrozen() > 0) {
               var1.setTicksFrozen(0);
            }

            if (var1.isOnFire()) {
               var1.clearFire();
            }

            FoodData var3 = var1.getFoodData();
            if (var3.getFoodLevel() < 20) {
               var3.setFoodLevel(20);
            }

            if (var3.getSaturationLevel() < 20.0F) {
               var3.setSaturation(20.0F);
            }

            var3.setExhaustion(0.0F);
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void keepAlive(Pre var0) {
      if (var0.getEntity() instanceof ServerPlayer var1 && angelForm(var1)) {
         float var3 = var0.getNewDamage();
         if (var0.getSource().is(DamageTypes.FALL)) {
            var0.setNewDamage(0.0F);
         } else if (var3 >= var1.getHealth()) {
            var0.setNewDamage(Math.max(0.0F, var1.getHealth() - 1.0F));
         }

         if (TRACE) {
            LogUtils.getLogger()
               .info("Angel normal hit reaction: incoming={} applied={} source={}", new Object[]{var3, var0.getNewDamage(), var0.getSource().getMsgId()});
         }
      }
   }

   public static int wings(Player var0) {
      return SharedCharacterProfile.read(var0).angelWings();
   }

   static int rawRank(Player var0) {
      return rank(var0, objective(var0.getScoreboard(), false));
   }

   private static ScoreHolder holder(Player var0) {
      return ScoreHolder.forNameOnly(var0.getUUID().toString());
   }

   private static int rank(Player var0, Objective var1) {
      if (var1 == null) {
         return 0;
      } else {
         ReadOnlyScoreInfo var2 = var0.getScoreboard().getPlayerScoreInfo(holder(var0), var1);
         return var2 == null ? 0 : var2.value();
      }
   }

   private static Objective objective(Scoreboard var0, boolean var1) {
      Objective var2 = var0.getObjective("rw_angel_rank_v1");
      return var2 == null && var1
         ? var0.addObjective("rw_angel_rank_v1", ObjectiveCriteria.DUMMY, Component.literal("Real Walkers angel rank"), RenderType.INTEGER, false, null)
         : var2;
   }

   private static void send(ServerPlayer var0, Player var1) {
      Objective var2 = objective(var0.getScoreboard(), true);
      if (ANNOUNCED.add(var0.connection)) {
         var0.connection.send(new ClientboundSetObjectivePacket(var2, 0));
      }

      var0.connection
         .send(new ClientboundSetScorePacket(holder(var1).getScoreboardName(), "rw_angel_rank_v1", rank(var1, var2), Optional.empty(), Optional.empty()));
   }

   @SubscribeEvent
   public static void commands(RegisterCommandsEvent var0) {
      var0.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("angelrank").requires(var0x -> var0x.hasPermission(2)))
               .then(
                  Commands.argument("player", EntityArgument.player())
                     .then(
                        Commands.argument("rank", IntegerArgumentType.integer(0, 6))
                           .executes(
                              var0x -> {
                                 ServerPlayer var1 = EntityArgument.getPlayer(var0x, "player");
                                 int var2 = IntegerArgumentType.getInteger(var0x, "rank");
                                 Scoreboard var3 = var1.getScoreboard();
                                 Objective var4 = objective(var3, true);
                                 if (var2 == 0) {
                                    var3.resetSinglePlayerScore(holder(var1), var4);
                                 } else {
                                    RobotBody.leaveForAngel(var1);
                                    PlayerNightmareState.clearPreview(var1);
                                    var3.getOrCreatePlayerScore(holder(var1), var4).set(var2);
                                 }

                                 syncFlight(var1, wingFlight(effectiveWings(var1)));

                                 for (ServerPlayer var6 : ((CommandSourceStack)var0x.getSource()).getServer().getPlayerList().getPlayers()) {
                                    send(var6, var1);
                                 }

                                 ((CommandSourceStack)var0x.getSource())
                                    .sendSuccess(
                                       () -> Component.literal(
                                             var2 == 0 ? "天使预览已退出，恢复所属阵营。" : "天使形态 " + var2 + " 阶。" + (var2 >= 2 ? "双击跳跃起飞，免疫摔伤。" : "单翼自带鞘翅：空中按跳跃滑翔，免疫摔伤。")
                                          ),
                                       true
                                    );
                                 return 1;
                              }
                           )
                     )
               )
         );
   }

   @SubscribeEvent
   public static void login(PlayerLoggedInEvent var0) {
      if (var0.getEntity() instanceof ServerPlayer var1) {
         for (ServerPlayer var3 : var1.server.getPlayerList().getPlayers()) {
            send(var1, var3);
         }

         send(var1, var1);
      }
   }

   @SubscribeEvent
   public static void respawn(PlayerRespawnEvent var0) {
      if (var0.getEntity() instanceof ServerPlayer var1) {
         for (ServerPlayer var3 : var1.server.getPlayerList().getPlayers()) {
            send(var1, var3);
         }
      }
   }

   @SubscribeEvent
   public static void tracking(StartTracking var0) {
      if (var0.getEntity() instanceof ServerPlayer var1 && var0.getTarget() instanceof ServerPlayer var2) {
         send(var1, var2);
      }
   }
}
