package dev.realwalkers.player;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.realwalkers.Walker;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Ordinary world chat from a Godone NPC; never uses a human player's signed-chat identity. */
@EventBusSubscriber(modid = "realwalkers")
public final class NpcSpeech {
    private static final double RANGE_SQUARED = 32 * 32;

    private NpcSpeech() {}

    public static int speakNearby(Walker actor, String message) {
        if (!(actor.level() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || !actor.isAlive() || level.getEntity(actor.getUUID()) != actor) return 0;
        var text = NpcSpeechText.normalize(message, 140);
        if (text.isEmpty()) return 0;
        String name = NpcSpeechText.normalize(actor.getName().getString(), 48).orElse("Godone");
        var line = Component.literal("[NPC] " + name + ": " + text.get());
        int sent = 0;
        for (var listener : level.players()) {
            if (!listener.isAlive() || listener.distanceToSqr(actor) > RANGE_SQUARED) continue;
            listener.sendSystemMessage(line);
            sent++;
        }
        return sent;
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("godonenpc")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("say")
                .then(Commands.argument("npc", UuidArgument.uuid())
                    .then(Commands.argument("message", StringArgumentType.greedyString())
                        .executes(ctx -> {
                            var source = ctx.getSource();
                            var actor = source.getLevel().getEntity(UuidArgument.getUuid(ctx, "npc"));
                            if (!(actor instanceof Walker walker) || !walker.isAlive()
                                  || source.getPosition().distanceToSqr(walker.position()) > RANGE_SQUARED) {
                                source.sendFailure(Component.literal("A live Godone NPC must be within 32 blocks."));
                                return 0;
                            }
                            int count = speakNearby(walker, StringArgumentType.getString(ctx, "message"));
                            if (count == 0) source.sendFailure(Component.literal("No nearby recipients, or invalid text."));
                            return count;
                        })))));
    }
}
