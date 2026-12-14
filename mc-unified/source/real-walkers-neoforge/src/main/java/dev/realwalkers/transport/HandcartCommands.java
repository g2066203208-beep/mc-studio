package dev.realwalkers.transport;

import dev.realwalkers.Walker;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@EventBusSubscriber(modid="realwalkers")
public final class HandcartCommands {
    @SubscribeEvent public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("godone_handcart").requires(s->s.hasPermission(2))
            .then(Commands.literal("hitch").then(Commands.argument("walker",EntityArgument.entity()).executes(c->{
                var s=c.getSource();
                if(EntityArgument.getEntity(c,"walker") instanceof Walker npc
                        && Handcart.hitchNew(s.getLevel(),npc,npc.getYRot())!=null) {
                    s.sendSuccess(()->Component.literal("Cargo handcart hitched."),false);return 1;
                }
                s.sendFailure(Component.literal("Select one unhitched Walker with clear, dry, supported ground behind it."));
                return 0;
            })))
            .then(Commands.literal("detach").then(Commands.argument("cart",EntityArgument.entity()).executes(c->{
                var s=c.getSource();
                if(EntityArgument.getEntity(c,"cart") instanceof Handcart cart && cart.detach(s.getLevel())) {
                    s.sendSuccess(()->Component.literal("Handcart detached; cargo retained."),false);return 1;
                }
                s.sendFailure(Component.literal("Select a handcart with a currently loaded puller."));
                return 0;
            }))));
    }
    private HandcartCommands() {}
}
