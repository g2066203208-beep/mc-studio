package dev.realwalkers.market;

import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Optional integration: absent mods never cause Godone to load their classes. */
@EventBusSubscriber(modid="realwalkers")
public final class MobileMarketCart {
    private static final boolean INSTALLED = ModList.get().isLoaded("sable")
            && ModList.get().isLoaded("astikorcartsredux");
    private MobileMarketCart() {}

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        if (!INSTALLED) return;
        e.getDispatcher().register(Commands.literal("godone_stall_cart")
            .then(Commands.literal("attach").requires(src -> src.hasPermission(2))
                .then(Commands.argument("handcart", EntityArgument.entity())
                    .then(Commands.argument("first", BlockPosArgument.blockPos())
                        .then(Commands.argument("last", BlockPosArgument.blockPos())
                            .executes(ctx -> SableMarketDeck.attach(ctx.getSource().getPlayerOrException(),
                                EntityArgument.getEntity(ctx, "handcart"),
                                BlockPosArgument.getLoadedBlockPos(ctx, "first"),
                                BlockPosArgument.getLoadedBlockPos(ctx, "last")))))))
            .then(Commands.literal("detach").then(Commands.argument("handcart", EntityArgument.entity())
                .executes(ctx -> SableMarketDeck.detach(ctx.getSource().getPlayerOrException(),
                        EntityArgument.getEntity(ctx,"handcart")))))
            .then(Commands.literal("status").then(Commands.argument("handcart", EntityArgument.entity())
                .executes(ctx -> SableMarketDeck.status(ctx.getSource().getPlayerOrException(),
                        EntityArgument.getEntity(ctx,"handcart"))))));
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        if (INSTALLED) SableMarketDeck.tick(e.getServer());
    }
}
