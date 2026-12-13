package dev.realwalkers.statue;

import com.mojang.logging.LogUtils;
import dev.realwalkers.territory.ChunkTerritoryIndex;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Reconciles approved roster anchors and places only their God Bone voxels, without loading chunks. */
@EventBusSubscriber(modid = "realwalkers")
public final class ProxyStatuePlacement {
    private record Placement(ProxyStatueRoster.Seat seat, AABB bounds, BlockPos pos, List<BlockPos> cells) {}
    private record Reservation(String faction, BlockPos pos, int yaw, boolean slim, boolean complete) {}
    private static List<Placement> placements = List.of();
    private static Map<UUID, Placement> byId = Map.of();
    private static long attempts;
    private static long rosterStamp = Long.MIN_VALUE;
    private static boolean tracking;

    @SubscribeEvent public static void start(ServerStartedEvent event) {
        rosterStamp = Long.MIN_VALUE;
        attempts = 0;
        tracking = true;
        reload(event.getServer().overworld(), true);
        discardLoadedStale(event.getServer().overworld());
    }

    @SubscribeEvent public static void stop(ServerStoppingEvent event) {
        tracking = false;
        install(List.of());
    }

    @SubscribeEvent public static void join(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof ProxyStatueEntity statue
            && isStaleDisplay(statue)) event.setCanceled(true);
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (!tracking || ++attempts % 20 != 0) return;
        var world = event.getServer().overworld();
        var before = byId;
        reload(world, attempts % 600 == 0);
        if (!before.equals(byId)) discardLoadedStale(world);
        if (placements.isEmpty()) return;
        var ledger = world.getDataStorage().computeIfAbsent(Ledger.FACTORY, "godone_proxy_statue_anchors");
        int index = (int)((attempts / 20L - 1) % placements.size());
        // Small bounded batch instead of polling every statue on every world tick.
        for (int i = 0; i < Math.min(2, placements.size()); i++) {
            reconcile(world, ledger, placements.get((index + i) % placements.size()));
        }
    }

    private static void reload(ServerLevel world, boolean first) {
        Path data = world.getServer().getWorldPath(LevelResource.ROOT).resolve("data");
        Path manifest = data.resolve("godone-divine-proxies.tsv");
        if (!Files.isRegularFile(manifest)) {
            install(List.of());
            rosterStamp = Long.MIN_VALUE;
            return;
        }
        try {
            long stamp = Files.getLastModifiedTime(manifest).toMillis() ^ Files.size(manifest);
            if (!first && stamp == rosterStamp) return;
            rosterStamp = stamp;
            if (Files.size(manifest) > 32_768) throw new IllegalArgumentException("Statue roster size");
            var rows = ProxyStatueRoster.decode(Files.readAllLines(manifest));
            var masks = new HashMap<String, Set<Long>>();
            var staged = new java.util.ArrayList<Placement>();
            for (var seat : rows) {
                Set<Long> mask = masks.get(seat.faction());
                if (mask == null) {
                    Path edges = data.resolve(seat.faction() + "-territory.edges");
                    if (!Files.isRegularFile(edges) || Files.size(edges) > 2_000_000)
                        throw new IllegalArgumentException("Missing faction border for " + seat.faction());
                    mask = ChunkTerritoryIndex.decode(Files.readAllLines(edges));
                    masks.put(seat.faction(), mask);
                }
                BlockPos base = new BlockPos(seat.x(), seat.y(), seat.z());
                var cells = GodBoneBlueprint.cells(seat.slim()).stream()
                    .map(voxel -> GodBoneBlueprint.rotate(voxel, seat.yaw()))
                    .map(v -> base.offset(v.x(), v.y(), v.z())).toList();
                // Also keep the original outer skins' sleeves and hats inside the faction.
                var box = new AABB(seat.x() - seat.radius() - .5, seat.y() - .1, seat.z() - seat.radius() - .5,
                    seat.x() + seat.radius() + .5, seat.y() + GodBoneBlueprint.HEIGHT + .5, seat.z() + seat.radius() + .5);
                if (!fitsFaction(world, mask, box)) {
                    LogUtils.getLogger().warn("Godone skipped a statue pedestal outside the validated territory for {}", seat.faction());
                    continue;
                }
                staged.add(new Placement(seat, box, base, cells));
            }
            install(staged);
        } catch (Exception ex) {
            install(List.of());
            LogUtils.getLogger().warn("Godone left proxy-statue placement inactive: roster or territory did not validate", ex);
        }
    }

    private static void install(List<Placement> placementsNow) {
        placements = List.copyOf(placementsNow);
        var lookup = new HashMap<UUID, Placement>();
        for (var placement : placements) lookup.put(placement.seat().statueId(), placement);
        byId = Map.copyOf(lookup);
    }

    private static void discardLoadedStale(ServerLevel world) {
        var stale = new java.util.ArrayList<ProxyStatueEntity>();
        for (var entity : world.getAllEntities())
            if (entity instanceof ProxyStatueEntity statue && isStaleDisplay(statue)) stale.add(statue);
        stale.forEach(ProxyStatueEntity::discard);
    }

    static boolean isStaleDisplay(ProxyStatueEntity entity) {
        if (!tracking) return false;
        var p = byId.get(entity.getUUID());
        return p == null || !p.pos().equals(entity.blockPosition())
            || !p.seat().faction().equals(entity.faction()) || !p.seat().proxy().equals(entity.proxyId())
            || p.seat().slim() != entity.slim()
            || p.seat().yaw() != Math.floorMod(Math.round(entity.getYRot()), 360);
    }

    private static boolean fitsFaction(ServerLevel world, Set<Long> mask, AABB box) {
        if (box.minY < world.getMinBuildHeight() + 1 || box.maxY >= world.getMaxBuildHeight()
            || !world.getWorldBorder().isWithinBounds(box)) return false;
        for (int x = chunk(box.minX); x <= chunk(box.maxX); x++)
            for (int z = chunk(box.minZ); z <= chunk(box.maxZ); z++)
                if (!mask.contains(ChunkTerritoryIndex.key(x, z))) return false;
        return true;
    }

    private static int chunk(double position) { return (int)Math.floor(position / 16.0); }

    private static void reconcile(ServerLevel world, Ledger ledger, Placement p) {
        var seat = p.seat();
        UUID id = seat.statueId();
        Reservation old = ledger.anchors.get(id);
        if (old != null && !matches(old, p)) return;
        UUID previousId = null;
        if (old == null) {
            for (var entry : ledger.anchors.entrySet()) {
                if (!entry.getValue().complete() || !matches(entry.getValue(), p) || byId.containsKey(entry.getKey())) continue;
                if (previousId != null) return; // uncertain historical ownership
                previousId = entry.getKey();
                old = entry.getValue();
            }
        }

        var source = world.getServer().getPlayerList().getPlayer(seat.proxy());
        var profile = source == null ? null : source.getGameProfile();
        if (world.getEntity(id) instanceof ProxyStatueEntity statue) {
            if (old != null && old.complete() && statue.proxyId().equals(seat.proxy()) && statue.faction().equals(seat.faction())
                && statue.blockPosition().equals(p.pos())) {
                statue.configure(seat.faction(), seat.proxy(), seat.name(), seat.slim(), profile);
            }
            return;
        }
        if (world.getEntity(id) != null) return;

        var a = p.bounds();
        for (int x = chunk(a.minX); x <= chunk(a.maxX); x++)
            for (int z = chunk(a.minZ); z <= chunk(a.maxZ); z++)
                if (world.getChunkSource().getChunkNow(x, z) == null
                    || !world.areEntitiesLoaded(ChunkPos.asLong(x, z))) return;

        if (!world.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, a, entity ->
            entity.isAlive() && !entity.isSpectator()).isEmpty()) return;

        // Preflight the entire shape before the first placement; no terrain edits or fluid replacement.
        Block bone = GodBoneBlock.block();
        var missing = new java.util.ArrayList<BlockPos>();
        for (BlockPos cell : p.cells()) {
            var state = world.getBlockState(cell);
            if (old != null && state.is(bone)) continue;
            if (!state.isAir() || !state.getFluidState().isEmpty()) return;
            if (cell.getY() == p.pos().getY()) {
                BlockPos floor = cell.below();
                if (!world.getBlockState(floor).isFaceSturdy(world, floor, Direction.UP)) return;
            }
            missing.add(cell);
        }

        // A completed statue deliberately left broken must not rebuild over survival gameplay.
        if (old != null && old.complete() && !missing.isEmpty()) return;
        if (previousId != null) {
            // This is a complete, roster-free seat. Transfer identity, not space or blocks.
            var retired = world.getEntity(previousId);
            if (retired != null && (!(retired instanceof ProxyStatueEntity oldSkin)
                || !oldSkin.blockPosition().equals(p.pos()) || !oldSkin.faction().equals(seat.faction()))) return;
            if (retired != null) retired.discard();
            ledger.anchors.remove(previousId);
            ledger.remember(id, seat.faction(), p.pos(), seat.yaw(), seat.slim(), true);
        } else if (old == null) ledger.remember(id, seat.faction(), p.pos(), seat.yaw(), seat.slim(), false);
        int limit = Math.min(96, missing.size());
        for (int i = 0; i < limit; i++) {
            BlockPos cell = missing.get(i);
            if (!world.getBlockState(cell).isAir()
                || !world.setBlock(cell, bone.defaultBlockState(), Block.UPDATE_ALL)) return;
        }
        if (missing.size() > limit) return;
        if (old == null || !old.complete()) ledger.remember(id, seat.faction(), p.pos(), seat.yaw(), seat.slim(), true);

        var statue = ProxyStatueTypes.type().create(world);
        if (statue == null) return;
        statue.setUUID(id);
        statue.moveTo(seat.x(), seat.y(), seat.z(), seat.yaw(), 0);
        statue.configure(seat.faction(), seat.proxy(), seat.name(), seat.slim(), profile);
        world.addFreshEntity(statue);  // optional skin shell only; God Bone is the statue itself
    }

    private static boolean matches(Reservation saved, Placement p) {
        return saved.faction().equals(p.seat().faction()) && saved.pos().equals(p.pos())
            && saved.yaw() == p.seat().yaw() && saved.slim() == p.seat().slim();
    }

    private static final class Ledger extends SavedData {
        private static final Factory<Ledger> FACTORY = new Factory<>(Ledger::new, Ledger::load);
        private final Map<UUID, Reservation> anchors = new HashMap<>();

        private static Ledger load(CompoundTag root, HolderLookup.Provider ignored) {
            var ledger = new Ledger();
            var tags = root.getList("Anchors", Tag.TAG_COMPOUND);
            for (int i = 0; i < tags.size(); i++) {
                CompoundTag tag = tags.getCompound(i);
                if (tag.hasUUID("Statue")) ledger.anchors.put(tag.getUUID("Statue"), new Reservation(tag.getString("Faction"), BlockPos.of(tag.getLong("Pos")), tag.getInt("Yaw"), tag.getBoolean("Slim"), tag.getBoolean("Complete")));
            }
            return ledger;
        }

        private void remember(UUID id, String faction, BlockPos pos, int yaw, boolean slim, boolean complete) {
            anchors.put(id, new Reservation(faction, pos.immutable(), yaw, slim, complete));
            setDirty();
        }

        @Override public CompoundTag save(CompoundTag root, HolderLookup.Provider ignored) {
            var tags = new ListTag();
            for (var entry : anchors.entrySet()) {
                CompoundTag tag = new CompoundTag();
                tag.putUUID("Statue", entry.getKey());
                tag.putString("Faction", entry.getValue().faction());
                tag.putLong("Pos", entry.getValue().pos().asLong());
                tag.putInt("Yaw", entry.getValue().yaw());
                tag.putBoolean("Slim", entry.getValue().slim());
                tag.putBoolean("Complete", entry.getValue().complete());
                tags.add(tag);
            }
            root.put("Anchors", tags);
            return root;
        }
    }

    private ProxyStatuePlacement() {}
}
