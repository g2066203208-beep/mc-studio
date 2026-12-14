package dev.realwalkers.blessing;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Only this unlinked dispatcher loads when the optional Sable dependency is absent. */
@EventBusSubscriber(modid="realwalkers")
public final class RagdollLeadEvents {
    private static boolean enabled(){
        return Boolean.getBoolean("godone.ragdollLead")
            && ModList.get().isLoaded("sable_player_ragdoll") && ModList.get().isLoaded("sable");
    }
    @SubscribeEvent public static void rightClick(RightClickBlock e) {
        if(enabled() && e.getEntity() instanceof ServerPlayer player) SableRagdollLeads.click(player,e);
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e) {
        if(enabled()) SableRagdollLeads.tick(e.getServer());
    }
    @SubscribeEvent public static void logout(PlayerLoggedOutEvent e) {
        if(enabled() && e.getEntity() instanceof ServerPlayer player) SableRagdollLeads.logout(player);
    }
    @SubscribeEvent public static void close(ServerStoppingEvent e) {
        if(enabled()) SableRagdollLeads.clear(e.getServer());
    }
    private RagdollLeadEvents() {}
}
