package dev.cloudwindow;

import com.mojang.logging.LogUtils;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import static dev.cloudwindow.PortalLightTransport.V;

/** Opt-in read-only probe, restricted to the existing Heaven QA world. */
@EventBusSubscriber(modid = "realwalkers")
public final class PortalLightOcclusionQa {
    private static final boolean ENABLED = Boolean.getBoolean("angelgate.lightOcclusionQa");
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        if (!ENABLED) return;
        event.getDispatcher().register(Commands.literal("qaheavenlight")
            .requires(s -> s.hasPermission(2) && !s.getServer().isDedicatedServer()
                && s.getLevel().dimension().equals(Level.OVERWORLD)
                && "CE Portal Walk QA".equals(s.getServer().getWorldData().getLevelName()))
            .executes(c -> {
                var s = c.getSource();
                var occlusion = new PortalLightWorldOcclusion(s.getLevel());
                V x = new V(1,0,0), z = new V(0,0,1), up = new V(0,1,0);
                var light = new PortalLightTransport(new V(8.5,319.125,8.5),
                    x,z,up,.5,.5,12,.12);
                double open = light.irradiance(true,new V(8.5,314,8.5),up,occlusion);
                double outside = light.irradiance(true,new V(9.5,314,8.5),up,occlusion);
                double closed = light.irradiance(false,new V(8.5,314,8.5),up,occlusion);
                String result = "CE_LIGHT_OCCLUSION openReceiver=" + open +
                    " outsideReceiver=" + outside + " closedReceiver=" + closed;
                LogUtils.getLogger().info(result);
                s.sendSuccess(() -> Component.literal(result),false);
                return 1;
            }));
    }
}
