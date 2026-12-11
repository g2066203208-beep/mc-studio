package dev.realwalkers;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Locale;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class SocialCommands {
   public static void register(RegisterCommandsEvent var0) {
      var0.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("walker").requires(var0x -> var0x.hasPermission(2)))
               .then(
                  ((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("social")
                              .then(
                                 Commands.literal("set")
                                    .then(
                                       Commands.argument("first", EntityArgument.entity())
                                          .then(
                                             Commands.argument("faction", StringArgumentType.word())
                                                .then(Commands.argument("temperament", StringArgumentType.word()).suggests((var0x, var1) -> {
                                                   for (Social.Temperament var5 : Social.Temperament.values()) {
                                                      var1.suggest(var5.name().toLowerCase(Locale.ROOT));
                                                   }

                                                   return var1.buildFuture();
                                                }).executes(var0x -> {
                                                   String var1 = StringArgumentType.getString(var0x, "faction");
                                                   if (!Social.validFaction(var1) && !var1.equals("-")) {
                                                      return result(
                                                         var0x, "Faction must use lower-case letters, digits or underscore (or - for no faction).", false
                                                      );
                                                   } else {
                                                      actor(var0x, "first").assignSocial(var1, StringArgumentType.getString(var0x, "temperament"));
                                                      return result(var0x, "Assigned walker social profile.", true);
                                                   }
                                                }))
                                          )
                                    )
                              ))
                           .then(
                              Commands.literal("affinity")
                                 .then(
                                    Commands.argument("first", EntityArgument.entity())
                                       .then(
                                          Commands.argument("second", EntityArgument.entity())
                                             .then(
                                                Commands.argument("preference", StringArgumentType.word())
                                                   .suggests((var0x, var1) -> var1.suggest("friend").suggest("avoid").suggest("default").buildFuture())
                                                   .executes(var0x -> {
                                                      Walker var1 = actor(var0x, "first");
                                                      Walker var2 = actor(var0x, "second");

                                                      Social.Affinity var3;
                                                      try {
                                                         var3 = Social.Affinity.valueOf(
                                                            StringArgumentType.getString(var0x, "preference").toUpperCase(Locale.ROOT)
                                                         );
                                                      } catch (IllegalArgumentException var5) {
                                                         return result(var0x, "Use friend, avoid or default.", false);
                                                      }

                                                      if (var1 == var2) {
                                                         return result(var0x, "Choose different walkers.", false);
                                                      } else {
                                                         var1.social.prefer(var2.getUUID(), var3);
                                                         var2.social.prefer(var1.getUUID(), var3);
                                                         return result(var0x, "Walker pair affinity: " + var3.name(), true);
                                                      }
                                                   })
                                             )
                                       )
                                 )
                           ))
                        .then(
                           Commands.literal("check")
                              .then(
                                 Commands.argument("first", EntityArgument.entity())
                                    .then(Commands.argument("second", EntityArgument.entity()).executes(var0x -> {
                                       Social.Plan var1 = Social.plan(actor(var0x, "first"), actor(var0x, "second"));
                                       return result(var0x, "Walker relation: " + var1.relation() + " / " + var1.lead() + " + " + var1.reply(), true);
                                    }))
                              )
                        ))
                     .then(
                        Commands.literal("meet")
                           .then(
                              Commands.argument("first", EntityArgument.entity())
                                 .then(
                                    Commands.argument("second", EntityArgument.entity())
                                       .executes(
                                          var0x -> {
                                             Walker var1 = actor(var0x, "first");
                                             Walker var2 = actor(var0x, "second");
                                             Social.Plan var3 = Social.plan(var1, var2);
                                             if (var3.relation() == Social.Relation.AVOID) {
                                                return result(var0x, "Walker relation: AVOID; no pause or emote.", true);
                                             } else {
                                                boolean var4 = Greeting.begin(var1, var2, var3, false);
                                                return result(
                                                   var0x,
                                                   var4
                                                      ? "Social encounter started: " + var3.lead() + " + " + var3.reply()
                                                      : "Both walkers need Emotecraft, firm ground and a clear view, and must be free of combat/greetings.",
                                                   var4
                                                );
                                             }
                                          }
                                       )
                                 )
                           )
                     )
               )
         );
   }

   private static Walker actor(CommandContext<CommandSourceStack> var0, String var1) throws CommandSyntaxException {
      Entity var3 = EntityArgument.getEntity(var0, var1);
      if (var3 instanceof Walker) {
         return (Walker)var3;
      } else {
         throw new SimpleCommandExceptionType(Component.literal("Choose a Real Walkers NPC.")).create();
      }
   }

   private static int result(CommandContext<CommandSourceStack> var0, String var1, boolean var2) {
      if (var2) {
         ((CommandSourceStack)var0.getSource()).sendSuccess(() -> Component.literal(var1), false);
      } else {
         ((CommandSourceStack)var0.getSource()).sendFailure(Component.literal(var1));
      }

      return var2 ? 1 : 0;
   }
}
