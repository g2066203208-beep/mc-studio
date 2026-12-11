package dev.realwalkers;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;

final class FactionStarts {
   private static final String FACTION = "RealWalkersStartFaction";
   static final String WANDERER = "wanderer";

   static void login(PlayerLoggedInEvent var0) {
      if (var0.getEntity() instanceof ServerPlayer var1) {
         faction(var1);
      }
   }

   static String faction(ServerPlayer var0) {
      CompoundTag var1 = var0.getPersistentData();
      CompoundTag var2 = var1.getCompound("PlayerPersisted");
      String var3 = var2.getString("RealWalkersStartFaction");
      if (var3.isBlank()) {
         var3 = "wanderer";
         var2.putString("RealWalkersStartFaction", var3);
         var1.put("PlayerPersisted", var2);
      }

      return var3;
   }

   static void register(RegisterCommandsEvent var0) {
      var0.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("civilization")
                        .then(
                           Commands.literal("stage")
                              .executes(
                                 var0x -> {
                                    ActorStage var1 = ActorStage.get(((CommandSourceStack)var0x.getSource()).getLevel());
                                    ChunkPos var2 = new ChunkPos(BlockPos.containing(((CommandSourceStack)var0x.getSource()).getPosition()));
                                    String var3 = var1.role(var2).map(Enum::name).orElse("none");
                                    ((CommandSourceStack)var0x.getSource())
                                       .sendSuccess(
                                          () -> Component.literal(
                                                "Actors: "
                                                   + var1.actors().size()
                                                   + " | Public road pedestrians: "
                                                   + var1.roadActors()
                                                   + " | Connections: "
                                                   + var1.links().size()
                                                   + " | Chunk role: "
                                                   + (
                                                      var1.isPublicRoad(var2, SettlementMap.get(((CommandSourceStack)var0x.getSource()).getLevel()))
                                                         ? "WANDERER_PUBLIC_ROAD"
                                                         : var3
                                                   )
                                             ),
                                          false
                                       );
                                    return var1.actors().size();
                                 }
                              )
                        ))
                     .then(Commands.literal("faction").executes(var0x -> {
                        ServerPlayer var1 = ((CommandSourceStack)var0x.getSource()).getPlayerOrException();
                        String var2 = faction(var1);
                        var1.sendSystemMessage(Component.translatableWithFallback("realwalkers.faction.current", "Affiliation: %s", new Object[]{name(var2)}));
                        return 1;
                     })))
                  .then(Commands.literal("level").then(Commands.argument("faction", StringArgumentType.word()).executes(var0x -> {
                     String var1 = StringArgumentType.getString(var0x, "faction");
                     int var2 = SettlementMap.get(((CommandSourceStack)var0x.getSource()).getLevel()).civilizationLevel(var1);
                     ((CommandSourceStack)var0x.getSource()).sendSuccess(() -> Component.literal(var1 + " civilization level: " + var2), false);
                     return var2;
                  }))))
               .then(
                  Commands.literal("status")
                     .executes(
                        var0x -> {
                           SettlementMap var1 = SettlementMap.get(((CommandSourceStack)var0x.getSource()).getLevel());

                           for (String var3 : ConcreteTerritories.IDS) {
                              if (!var1.town(var3).isEmpty()) {
                                 ((CommandSourceStack)var0x.getSource())
                                    .sendSuccess(
                                       () -> Component.translatableWithFallback(
                                             "realwalkers.civilization.status",
                                             "%s: civilization level %s; %s chunks; next threshold %s (maximum level 3).",
                                             new Object[]{
                                                name(var3), var1.civilizationLevel(var3), var1.town(var3).size(), var1.nextCivilizationThreshold(var3)
                                             }
                                          ),
                                       false
                                    );
                              }
                           }

                           return 1;
                        }
                     )
               )
         );
   }

   static Component name(String var0) {
      String var1 = switch (var0) {
         case "wanderer" -> "Wanderers";
         case "starter" -> "Founders' Camp";
         case "wayfarer" -> "Wayfarers' Camp";
         default -> var0;
      };
      return Component.translatableWithFallback("realwalkers.faction." + var0, var1);
   }
}
