package dev.realwalkers.skins;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** In-save reservations survive unloading, death and restart; neither pack removal nor a reload recycles a skin. */
@EventBusSubscriber(modid = "realwalkers")
public final class NpcSkinReservations extends SavedData {
    private static final Factory<NpcSkinReservations> FACTORY =
        new Factory<>(NpcSkinReservations::new, NpcSkinReservations::load,null);
    private static volatile List<NpcSkinCatalog.Skin> catalog = List.of();
    private static NpcSkinReservations stagedQa;
    private final Map<UUID, NpcSkinCatalog.Skin> assignments = new HashMap<>();
    private final HashSet<String> used = new HashSet<>();

    @SubscribeEvent public static void start(ServerStartedEvent event) {
        catalog = List.of();
        var path = event.getServer().getWorldPath(LevelResource.ROOT).resolve("data/godone-qualified-npc-skins.tsv");
        stagedQa = null;
        var reviewed = path.resolveSibling("godone-source-reviewed-npc-skins.tsv");
        if (!Files.isRegularFile(path) && Files.isRegularFile(reviewed)) {
            try {
                if (Files.size(reviewed)>2_000_000) throw new IllegalArgumentException("oversized reviewed skin catalog");
                catalog = NpcSkinCatalog.decodeSourceReviewed(Files.readAllLines(reviewed));
                LogUtils.getLogger().info("GODONE_NPC_SKIN_SOURCE_REVIEWED {} (persistent no-reuse pool)", catalog.size());
            } catch (Exception ex) {
                LogUtils.getLogger().warn("Godone left the reviewed NPC skin import inactive",ex);
            }
            return;
        }
        if (!Files.isRegularFile(path)) {
            // Development previews opt in explicitly. Normal worlds use the user's bundled reviewed corpus.
            if(!Boolean.getBoolean("godone.qa.stagedNpcSkins")){
                loadBundled(event);return;
            }
            // Staged previews never become qualified reservations or alter the save journal.
            var preview = path.resolveSibling("godone-qualified-npc-skins.staging.tsv");
            if (!Files.isRegularFile(preview)) return;
            try {
                if (Files.size(preview) > 2048) throw new IllegalArgumentException("oversized QA skin manifest");
                catalog = NpcSkinCatalog.decodeStagedQa(Files.readAllLines(preview));
                stagedQa = new NpcSkinReservations();
                LogUtils.getLogger().warn("GODONE_NPC_SKIN_QA_UNVERIFIED {} (session only)", catalog.size());
            } catch (Exception ex) {
                LogUtils.getLogger().warn("Godone left the staged NPC skin preview inactive", ex);
            }
            return;
        }
        try {
            if (Files.size(path) > 2_000_000) throw new IllegalArgumentException("oversized skin catalog");
            catalog = NpcSkinCatalog.decode(Files.readAllLines(path));
            LogUtils.getLogger().info("GODONE_NPC_SKIN_QUALIFIED {}", catalog.size());
        } catch (Exception ex) {
            LogUtils.getLogger().warn("Godone left the optional NPC skin catalog inactive", ex);
        }
    }

    private static void loadBundled(ServerStartedEvent event) {
        try{
            var key=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("realwalkers","npc_skins/source_reviewed.tsv");
            var packed=event.getServer().getResourceManager().getResource(key);
            try(var in=packed.isPresent()?packed.get().open():
                     NpcSkinReservations.class.getResourceAsStream("/data/godone-source-reviewed-npc-skins.tsv")){
                if(in==null)return;
                byte[] content=in.readNBytes(2_000_001);
                if(content.length>2_000_000)throw new IllegalArgumentException("oversized bundled skin catalog");
                catalog=NpcSkinCatalog.decodeSourceReviewed(new String(content,java.nio.charset.StandardCharsets.UTF_8).lines().toList());
                LogUtils.getLogger().info("GODONE_NPC_SKIN_BUNDLED {} (persistent no-reuse pool)",catalog.size());
            }
        }catch(Exception ex){LogUtils.getLogger().warn("Godone could not load the bundled reviewed NPC skins",ex);}
    }

    @SubscribeEvent public static void stop(ServerStoppingEvent event) { catalog = List.of(); stagedQa = null; }

    public static String assign(ServerLevel level, UUID id) {
        var available = catalog;
        if (available.isEmpty()) return "";
        var qa = stagedQa;
        var reservations = qa != null ? qa : level.getServer().overworld().getDataStorage()
            .computeIfAbsent(FACTORY, "godone_npc_skin_reservations");
        var old = reservations.assignments.get(id);
        if (old != null) return old.key();
        if (reservations.used.size() >= 16_384) return "";
        var chosen = NpcSkinCatalog.choose(available, reservations.used, id, level.getSeed());
        if (chosen == null) return "";
        reservations.assignments.put(id, chosen);
        reservations.used.add(chosen.digest());
        if (qa == null) reservations.setDirty();
        return chosen.key();
    }

    private static NpcSkinReservations load(CompoundTag root, HolderLookup.Provider ignored) {
        var reservations = new NpcSkinReservations();
        var items = root.getList("Assignments", Tag.TAG_COMPOUND);
        if (items.size() > 16_384) throw new IllegalArgumentException("oversized NPC skin journal");
        for (Tag item : items) {
            var row = (CompoundTag)item;
            String digest = row.getString("Digest");
            if (!row.hasUUID("Npc") || !NpcSkinCatalog.validDigest(digest)) continue;
            reservations.used.add(digest);
            reservations.assignments.putIfAbsent(row.getUUID("Npc"), new NpcSkinCatalog.Skin(digest, row.getBoolean("Slim")));
        }
        return reservations;
    }

    @Override public CompoundTag save(CompoundTag root, HolderLookup.Provider ignored) {
        var rows = new ListTag();
        for (var entry : assignments.entrySet()) {
            var row = new CompoundTag();
            row.putUUID("Npc", entry.getKey());
            row.putString("Digest", entry.getValue().digest());
            row.putBoolean("Slim", entry.getValue().slim());
            rows.add(row);
        }
        root.put("Assignments", rows);
        return root;
    }
}
