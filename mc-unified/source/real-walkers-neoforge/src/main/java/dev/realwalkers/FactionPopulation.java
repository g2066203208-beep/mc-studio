package dev.realwalkers;

import java.util.Map;
import java.util.TreeMap;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

/** Server save-wide census. No scans, no chunk tickets, and no change to AI behavior. */
@EventBusSubscriber(modid = "realwalkers")
public final class FactionPopulation extends SavedData {
    private static final Factory<FactionPopulation> FACTORY =
        new Factory<>(FactionPopulation::new, FactionPopulation::load);
    private final FactionPopulationLedger ledger = new FactionPopulationLedger();

    private static FactionPopulation of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "godone_faction_population");
    }

    /** Explicit changes on registered NPCs; on-spawn assignments are observed at join. */
    static void membershipChanged(Walker npc) {
        if (npc.level() instanceof ServerLevel level && npc.isAlive()
                && level.getEntity(npc.getUUID()) == npc) {
            of(level.getServer()).observe(npc);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void join(EntityJoinLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof Walker npc
                && npc.isAlive()) {
            of(level.getServer()).observe(npc);
        }
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Walker npc)) return;
        var reason = npc.getRemovalReason();
        // Death events can be canceled; only actual destruction/removal retires the identity.
        if (reason == RemovalReason.KILLED || reason == RemovalReason.DISCARDED) {
            var census = of(level.getServer());
            if (census.ledger.depart(npc.getUUID(), true)) census.setDirty();
        }
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("walkerpopulation").requires(s -> s.hasPermission(2))
            .executes(c -> {
                var counts = new TreeMap<>(counts(c.getSource().getServer()));
                int total = counts.values().stream().mapToInt(Integer::intValue).sum();
                c.getSource().sendSuccess(() -> Component.literal(
                    "Godone recorded faction residents (including unloaded): " + total + " " + counts), false);
                return total;
            }));
    }

    public static Map<String, Integer> counts(MinecraftServer server) {
        return of(server).ledger.countSnapshot();
    }

    private void observe(Walker npc) {
        if (ledger.observe(npc.getUUID(), npc.social.faction)) setDirty();
    }

    private static FactionPopulation load(CompoundTag root, HolderLookup.Provider ignored) {
        var census = new FactionPopulation();
        for (Tag tag : root.getList("Members", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) tag;
            if (row.hasUUID("Npc")) census.ledger.observe(row.getUUID("Npc"), row.getString("Faction"));
        }
        return census;
    }

    @Override public CompoundTag save(CompoundTag root, HolderLookup.Provider ignored) {
        var rows = new ListTag();
        ledger.memberSnapshot().forEach((id, faction) -> {
            var row = new CompoundTag();
            row.putUUID("Npc", id);
            row.putString("Faction", faction);
            rows.add(row);
        });
        root.put("Members", rows);
        return root;
    }
}
