package dev.realwalkers.work;

import dev.realwalkers.Walker;
import java.util.Locale;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Opt-in singleplayer QA only; never transfers items or opens a chest. */
@EventBusSubscriber(modid="realwalkers")
public final class WorkerStationProbe {
    private WorkerStationProbe() {}

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        if (!Boolean.getBoolean("godone.qa.workstation")) return;
        event.getDispatcher().register(Commands.literal("godoneworker")
            .requires(src -> src.hasPermission(2) && !src.getServer().isDedicatedServer()
                && src.getPlayer()!=null && !(src.getPlayer() instanceof FakePlayer))
            .then(Commands.literal("probe")
                .then(Commands.argument("npc",UuidArgument.uuid())
                    .then(Commands.argument("chest",BlockPosArgument.blockPos()).executes(ctx -> {
                        var source=ctx.getSource();
                        var world=source.getLevel();
                        var player=source.getPlayerOrException();
                        var pos=BlockPosArgument.getBlockPos(ctx,"chest");
                        var entity=world.getEntity(UuidArgument.getUuid(ctx,"npc"));
                        if (player.level()!=world || !(entity instanceof Walker walker) ||
                            player.distanceToSqr(walker)>64 || player.distanceToSqr(Vec3.atCenterOf(pos))>64) {
                            source.sendFailure(Component.literal("Godone: loaded local Walker and chest must be within 8 blocks."));
                            return 0;
                        }
                        var reason=VanillaWorkstations.probe(walker,pos);
                        source.sendSuccess(()->Component.literal("Godone station probe: "+
                            reason.name().toLowerCase(Locale.ROOT)+" (no items moved; no permission granted)"),false);
                        return reason==VanillaWorkstations.Failure.NONE?1:0;
                    })))));
    }
}
