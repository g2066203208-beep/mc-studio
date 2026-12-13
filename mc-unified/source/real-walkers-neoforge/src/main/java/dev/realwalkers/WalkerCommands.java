package dev.realwalkers;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

final class WalkerCommands {
   static void register(RegisterCommandsEvent var0) {
      var0.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                                                                  "walker"
                                                               )
                                                               .requires(var0x -> var0x.hasPermission(2)))
                                                            .then(
                                                               Commands.literal("greet")
                                                                  .then(
                                                                     Commands.argument("firstWalker", EntityArgument.entity())
                                                                        .then(
                                                                           Commands.argument("secondWalker", EntityArgument.entity())
                                                                              .executes(
                                                                                 var0x -> reply(
                                                                                       var0x,
                                                                                       Greeting.start(
                                                                                          walker(EntityArgument.getEntity(var0x, "firstWalker")),
                                                                                          walker(EntityArgument.getEntity(var0x, "secondWalker"))
                                                                                       )
                                                                                    )
                                                                              )
                                                                        )
                                                                  )
                                                            ))
                                                         .then(
                                                            ((LiteralArgumentBuilder)Commands.literal("duel").requires(var0x -> Duel.ENABLED))
                                                               .then(
                                                                  Commands.argument("sword", BlockPosArgument.blockPos())
                                                                     .then(
                                                                        Commands.argument("axe", BlockPosArgument.blockPos())
                                                                           .executes(
                                                                              var0x -> reply(
                                                                                    var0x,
                                                                                    Duel.create(
                                                                                       (CommandSourceStack)var0x.getSource(),
                                                                                       BlockPosArgument.getLoadedBlockPos(var0x, "sword"),
                                                                                       BlockPosArgument.getLoadedBlockPos(var0x, "axe")
                                                                                    )
                                                                                 )
                                                                           )
                                                                     )
                                                               )
                                                         ))
                                                      .then(
                                                         ((LiteralArgumentBuilder)Commands.literal("simplyduel").requires(var0x -> Duel.ENABLED))
                                                            .then(
                                                               Commands.argument("rapier", BlockPosArgument.blockPos())
                                                                  .then(
                                                                     Commands.argument("hammer", BlockPosArgument.blockPos())
                                                                        .executes(
                                                                           var0x -> reply(
                                                                                 var0x,
                                                                                 Duel.createSimply(
                                                                                    (CommandSourceStack)var0x.getSource(),
                                                                                    BlockPosArgument.getLoadedBlockPos(var0x, "rapier"),
                                                                                    BlockPosArgument.getLoadedBlockPos(var0x, "hammer")
                                                                                 )
                                                                              )
                                                                        )
                                                                  )
                                                            )
                                                      ))
                                                   .then(townCommands()))
                                                .then(roadCommands()))
                                             .then(
                                                Commands.literal("commute")
                                                   .then(Commands.argument("who", EntityArgument.entity()).then(word("name").executes(var0x -> {
                                                      Walker var1 = walker(EntityArgument.getEntity(var0x, "who"));
                                                      if (!var1.startCommute(name(var0x, "name"))) {
                                                         throw failed("The road must reach its destination, and the walker must be inside the starting town.");
                                                      } else {
                                                         return say((CommandSourceStack)var0x.getSource(), var1);
                                                      }
                                                   })))
                                             ))
                                          .then(
                                             Commands.literal("rank")
                                                .then(
                                                   ((RequiredArgumentBuilder)Commands.argument("who", EntityArgument.entity())
                                                         .executes(
                                                            var0x -> reply(
                                                                  var0x, "Character rank: " + walker(EntityArgument.getEntity(var0x, "who")).characterRank()
                                                               )
                                                         ))
                                                      .then(Commands.argument("rank", IntegerArgumentType.integer(1, 6)).executes(var0x -> {
                                                         Walker var1 = walker(EntityArgument.getEntity(var0x, "who"));
                                                         int var2 = IntegerArgumentType.getInteger(var0x, "rank");
                                                         var1.setCharacterRank(var2);
                                                         return reply(var0x, "Character rank " + var2 + "; wings " + var1.angelWings() + ".");
                                                      }))
                                                )
                                          ))
                                       .then(
                                          Commands.literal("angelrank")
                                             .then(
                                                Commands.argument("who", EntityArgument.entity())
                                                   .then(Commands.argument("rank", IntegerArgumentType.integer(1, 6)).executes(var0x -> {
                                                      Walker var1 = walker(EntityArgument.getEntity(var0x, "who"));
                                                      int var2 = IntegerArgumentType.getInteger(var0x, "rank");
                                                      if (!var1.setAngelRank(var2)) {
                                                         throw failed("Only an angel Walker has angel ranks.");
                                                      } else {
                                                         return reply(var0x, "Angel rank " + var2 + "; wings " + var1.angelWings() + ".");
                                                      }
                                                   }))
                                             )
                                       ))
                                    .then(
                                       Commands.literal("spawn")
                                          .then(
                                             Commands.argument("at", BlockPosArgument.blockPos())
                                                .executes(
                                                   var0x -> spawn((CommandSourceStack)var0x.getSource(), BlockPosArgument.getLoadedBlockPos(var0x, "at"), "")
                                                )
                                          )
                                    ))
                                 .then(
                                    Commands.literal("spawnzombie")
                                       .then(
                                          Commands.argument("at", BlockPosArgument.blockPos())
                                             .executes(
                                                var0x -> spawn((CommandSourceStack)var0x.getSource(), BlockPosArgument.getLoadedBlockPos(var0x, "at"), "undead")
                                             )
                                       )
                                 ))
                              .then(
                                 Commands.literal("spawnangel")
                                    .then(
                                       Commands.argument("at", BlockPosArgument.blockPos())
                                          .executes(
                                             var0x -> spawn((CommandSourceStack)var0x.getSource(), BlockPosArgument.getLoadedBlockPos(var0x, "at"), "angel")
                                          )
                                    )
                              ))
                           .then(
                              Commands.literal("point")
                                 .then(
                                    Commands.argument("who", EntityArgument.entity())
                                       .then(
                                          Commands.argument("at", BlockPosArgument.blockPos())
                                             .executes(
                                                var0x -> {
                                                   Walker var1 = walker(EntityArgument.getEntity(var0x, "who"));
                                                   if (!var1.addWaypoint(BlockPosArgument.getLoadedBlockPos(var0x, "at"))) {
                                                      throw failed(
                                                         "Invalid waypoint: use a loaded point within 24 blocks of the previous and first points. No consecutive duplicates. Maximum 32 points."
                                                      );
                                                   } else {
                                                      return say((CommandSourceStack)var0x.getSource(), var1);
                                                   }
                                                }
                                             )
                                       )
                                 )
                           ))
                        .then(
                           Commands.literal("area")
                              .then(
                                 Commands.argument("who", EntityArgument.entity())
                                    .then(
                                       Commands.argument("corner1", BlockPosArgument.blockPos())
                                          .then(Commands.argument("corner2", BlockPosArgument.blockPos()).executes(var0x -> {
                                             Walker var1 = walker(EntityArgument.getEntity(var0x, "who"));
                                             if (!var1.setArea(
                                                BlockPosArgument.getLoadedBlockPos(var0x, "corner1"), BlockPosArgument.getLoadedBlockPos(var0x, "corner2")
                                             )) {
                                                throw failed("Use loaded bounding corners within 24 × 9 × 24 blocks, containing the walker.");
                                             } else {
                                                return say((CommandSourceStack)var0x.getSource(), var1);
                                             }
                                          }))
                                    )
                              )
                        ))
                     .then(
                        Commands.literal("status")
                           .then(
                              Commands.argument("who", EntityArgument.entity())
                                 .executes(var0x -> say((CommandSourceStack)var0x.getSource(), walker(EntityArgument.getEntity(var0x, "who"))))
                           )
                     ))
                  .then(Commands.literal("stop").then(Commands.argument("who", EntityArgument.entity()).executes(var0x -> {
                     Walker var1 = walker(EntityArgument.getEntity(var0x, "who"));
                     var1.stopWalking();
                     return say((CommandSourceStack)var0x.getSource(), var1);
                  }))))
               .then(Commands.literal("clear").then(Commands.argument("who", EntityArgument.entity()).executes(var0x -> {
                  Walker var1 = walker(EntityArgument.getEntity(var0x, "who"));
                  var1.resetRoute();
                  return say((CommandSourceStack)var0x.getSource(), var1);
               })))
         );
      var basics = Commands.literal("walker").requires(source -> source.hasPermission(2));
      var weaponChoice = Commands.argument("weapon", StringArgumentType.word())
         .suggests((context, builder) -> SharedSuggestionProvider.suggest(
            new String[]{"wooden_sword", "stone_sword", "stone_axe"}, builder))
         .executes(WalkerCommands::equipBasicWeapon);
      basics.then(Commands.literal("basicweapon").then(Commands.argument("who", EntityArgument.entity()).then(weaponChoice)));

      var axePosition = Commands.argument("axe", BlockPosArgument.blockPos()).executes(context -> {
         BlockPos sword = BlockPosArgument.getLoadedBlockPos(context, "sword");
         BlockPos axe = BlockPosArgument.getLoadedBlockPos(context, "axe");
         return reply(context, Duel.createBasic(context.getSource(), sword, axe));
      });
      basics.then(Commands.literal("basicduel").requires(source -> Duel.ENABLED)
         .then(Commands.argument("sword", BlockPosArgument.blockPos()).then(axePosition)));
      var0.getDispatcher().register(basics);
   }

   private static int equipBasicWeapon(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
      Walker npc = walker(EntityArgument.getEntity(context, "who"));
      if (!npc.getMainHandItem().isEmpty() || npc.isDuelParticipant()) {
         throw failed("Equip only an idle Godone NPC with an empty main hand.");
      }
      String weapon = StringArgumentType.getString(context, "weapon");
      Item requested = switch (weapon) {
         case "wooden_sword" -> Items.WOODEN_SWORD;
         case "stone_sword" -> Items.STONE_SWORD;
         case "stone_axe" -> Items.STONE_AXE;
         default -> throw failed("Choose wooden_sword, stone_sword, or stone_axe.");
      };
      npc.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(requested));
      return reply(context, "Equipped " + npc.getName().getString() + " with " + weapon + ".");
   }

   private static LiteralArgumentBuilder<CommandSourceStack> townCommands() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("town")
               .then(Commands.literal("add").then(word("name").then(coord("x").then(coord("z").executes(var0 -> {
                  if (!map(var0).addTownChunk(name(var0, "name"), chunk(var0))) {
                     throw failed("Use a unique chunk adjacent to the existing town and a short lowercase ID.");
                  } else {
                     return reply(var0, "Town " + name(var0, "name") + " includes " + chunk(var0));
                  }
               }))))))
            .then(Commands.literal("shelter").then(word("name").then(Commands.argument("enabled", BoolArgumentType.bool()).executes(var0 -> {
               if (!map(var0).flagShelter(name(var0, "name"), BoolArgumentType.getBool(var0, "enabled"))) {
                  throw failed("Unknown town.");
               } else {
                  return reply(var0, "Town shelter flag updated.");
               }
            })))))
         .then(Commands.literal("list").executes(var0 -> reply(var0, map(var0).overview())));
   }

   private static LiteralArgumentBuilder<CommandSourceStack> roadCommands() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("road")
               .then(Commands.literal("start").then(word("name").then(word("from").then(word("to").then(coord("x").then(coord("z").executes(var0 -> {
                  if (!map(var0).startRoad(name(var0, "name"), name(var0, "from"), name(var0, "to"), chunk(var0))) {
                     throw failed("Use a new short lowercase road ID, two distinct towns and a start chunk inside the first town.");
                  } else {
                     return reply(var0, "Road " + name(var0, "name") + " starts in " + chunk(var0));
                  }
               }))))))))
            .then(
               Commands.literal("append")
                  .then(
                     word("name")
                        .then(
                           coord("x")
                              .then(
                                 coord("z")
                                    .executes(
                                       var0 -> {
                                          String var1 = name(var0, "name");
                                          if (!map(var0).appendRoad(var1, chunk(var0))) {
                                             throw failed("Append an unused edge-adjacent chunk to an unfinished road.");
                                          } else {
                                             SettlementMap.Road var2 = map(var0).road(var1);
                                             return reply(
                                                var0,
                                                "Road "
                                                   + var1
                                                   + " has "
                                                   + var2.chunks().size()
                                                   + " chunks"
                                                   + (map(var0).complete(var2) ? " and is complete." : ". Add chunks until it reaches " + var2.b() + ".")
                                             );
                                          }
                                       }
                                    )
                              )
                        )
                  )
            ))
         .then(Commands.literal("list").executes(var0 -> reply(var0, map(var0).overview())));
   }

   private static int reply(CommandContext<CommandSourceStack> var0, String var1) {
      ((CommandSourceStack)var0.getSource()).sendSuccess(() -> Component.literal(var1), false);
      return 1;
   }

   private static SettlementMap map(CommandContext<CommandSourceStack> var0) {
      return SettlementMap.get(((CommandSourceStack)var0.getSource()).getLevel());
   }

   private static String name(CommandContext<CommandSourceStack> var0, String var1) {
      return StringArgumentType.getString(var0, var1);
   }

   private static ChunkPos chunk(CommandContext<CommandSourceStack> var0) {
      return new ChunkPos(IntegerArgumentType.getInteger(var0, "x"), IntegerArgumentType.getInteger(var0, "z"));
   }

   private static RequiredArgumentBuilder<CommandSourceStack, String> word(String var0) {
      return Commands.argument(var0, StringArgumentType.word());
   }

   private static RequiredArgumentBuilder<CommandSourceStack, Integer> coord(String var0) {
      return Commands.argument(var0, IntegerArgumentType.integer(-1875000, 1875000));
   }

   private static int spawn(CommandSourceStack var0, BlockPos var1, String var2) throws CommandSyntaxException {
      ServerLevel var3 = var0.getLevel();
      Walker var4 = (Walker)Walkers.TYPE.get().create(var3);
      if (var4 != null && var3.getWorldBorder().isWithinBounds(var1)) {
         var4.moveTo((double)var1.getX() + 0.5, (double)var1.getY(), (double)var1.getZ() + 0.5, 0.0F, 0.0F);
         if (!var2.isEmpty()) {
            var4.assignSocial(var2, "neutral");
         }

         if ("undead".equals(var2)) {
            Item var5 = Items.IRON_HELMET;
            Item var6 = Items.IRON_CHESTPLATE;
            Item var7 = Items.IRON_LEGGINGS;
            Item var8 = Items.IRON_BOOTS;
            var4.setItemSlot(EquipmentSlot.HEAD, var5.getDefaultInstance());
            var4.setItemSlot(EquipmentSlot.CHEST, var6.getDefaultInstance());
            var4.setItemSlot(EquipmentSlot.LEGS, var7.getDefaultInstance());
            var4.setItemSlot(EquipmentSlot.FEET, var8.getDefaultInstance());
         }

         if (var3.noCollision(var4, var4.getBoundingBox()) && var3.addFreshEntity(var4)) {
            return say(var0, var4);
         } else {
            throw failed("Walker needs two blocks of clear space.");
         }
      } else {
         throw failed("Invalid walker spawn.");
      }
   }

   private static Walker walker(Entity var0) throws CommandSyntaxException {
      if (var0 instanceof Walker var1 && var1.isAlive()) {
         return var1;
      }

      throw failed("Select one living Real Walkers entity.");
   }

   private static int say(CommandSourceStack var0, Walker var1) {
      var0.sendSuccess(() -> Component.literal(var1.getName().getString() + ": " + var1.describe()), false);
      return 1;
   }

   private static CommandSyntaxException failed(String var0) {
      return new SimpleCommandExceptionType(Component.literal(var0)).create();
   }

   private WalkerCommands() {
   }
}
