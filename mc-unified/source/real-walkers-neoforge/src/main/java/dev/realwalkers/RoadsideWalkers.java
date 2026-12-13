package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Sparse native Godone foot traffic on surveyed pedestrian shoulders, not a wagon-lane spawner. */
@EventBusSubscriber(modid = "realwalkers")
public final class RoadsideWalkers {
    private static final String OWNER = "GodoneRoadsideSite";
    private static final String REVERSE = "GodoneRoadsideReverse";
    private static final int MAX_ACTIVE = 2;
    private record Site(String id, UUID uuid, BlockPos a, BlockPos b) {
        boolean contains(BlockPos p) {
            return p.getX() >= a.getX() && p.getX() <= b.getX()
                    && p.getZ() == a.getZ() && Math.abs(p.getY() - a.getY()) <= 1;
        }
    }
    private static List<Site> sites = List.of();
    private RoadsideWalkers() {}

    @SubscribeEvent public static void load(ServerStartedEvent event) {
        sites = List.of();
        if (!Boolean.getBoolean("godone.roadsideWalkers")) return;
        try {
            var server = event.getServer();
            var file = server.getWorldPath(LevelResource.ROOT).resolve("data/godone-roadside-walkers.tsv");
            if (!Files.isRegularFile(file)) return;
            if (Files.size(file) > 16_384) throw new IllegalArgumentException("site file too large");
            var result = new ArrayList<Site>();
            var names = new HashSet<String>();
            for (String line : Files.readAllLines(file)) {
                if (line.isBlank() || line.startsWith("#")) continue;
                var f = line.split("\t", -1);
                if (f.length != 5 || result.size() >= 64 || !f[0].matches("[a-z0-9_-]{1,32}") || !names.add(f[0])) {
                    throw new IllegalArgumentException("invalid roadside site");
                }
                int x = Integer.parseInt(f[1]), y = Integer.parseInt(f[2]), z = Integer.parseInt(f[3]), end = Integer.parseInt(f[4]);
                var a = new BlockPos(x, y, z); var b = new BlockPos(end, y, z);
                if ((long) end - x < 8 || (long) end - x > 24 || server.overworld().isOutsideBuildHeight(a)
                        || !server.overworld().getWorldBorder().isWithinBounds(a) || !server.overworld().getWorldBorder().isWithinBounds(b)) {
                    throw new IllegalArgumentException("roadside leg outside its bounds");
                }
                for (var other : result) if (other.a.distSqr(a) < 192L * 192L) throw new IllegalArgumentException("sites too close");
                var uuid = UUID.nameUUIDFromBytes(("godone/roadside/" + server.overworld().getSeed() + "/" + f[0]).getBytes(StandardCharsets.UTF_8));
                result.add(new Site(f[0], uuid, a, b));
            }
            sites = List.copyOf(result);
            LogUtils.getLogger().info("GODONE_ROADSIDE_SITES configured={}", sites.size());
        } catch (Exception ex) {
            LogUtils.getLogger().warn("Godone roadside walkers disabled: invalid site file", ex);
        }
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (sites.isEmpty() || server.getTickCount() % 10 != 0) return;
        ServerLevel level = server.overworld();
        int active = 0;
        for (Site site : sites) if (level.getEntity(site.uuid) instanceof Walker walker && walker.isAlive()
                && site.id.equals(walker.getPersistentData().getString(OWNER))) active++;
        for (Site site : sites) {
            var entity = level.getEntity(site.uuid);
            if (entity instanceof Walker walker && site.id.equals(walker.getPersistentData().getString(OWNER))) {
                if (walker.isAlive() && walker.onGround() && !walker.isPassenger()) drive(level, site, walker);
            } else if (entity == null && active < MAX_ACTIVE && server.getTickCount() % 40 == 0
                    && level.random.nextInt(3) == 0 && ready(level, site) && spawn(level, site)) {
                active++;
            }
        }
    }

    private static boolean ready(ServerLevel level, Site site) {
        for (int cx = site.a.getX() >> 4; cx <= site.b.getX() >> 4; cx++) {
            if (level.getChunkSource().getChunkNow(cx, site.a.getZ() >> 4) == null) return false;
        }
        return true;
    }

    private static boolean spawn(ServerLevel level, Site site) {
        boolean reverse = level.random.nextBoolean();
        BlockPos end = reverse ? site.b : site.a;
        Vec3 feet = Vec3.atBottomCenterOf(end);
        boolean audience = false;
        for (var player : level.players()) {
            if (player.isSpectator() || !player.isAlive()) continue;
            double d = player.distanceToSqr(feet.x, feet.y, feet.z);
            if (d < 20 * 20) return false;
            if (d <= 76 * 76) {
                audience = true;
                Vec3 look = player.getViewVector(1);
                Vec3 to = feet.add(0, 1, 0).subtract(player.getEyePosition());
                if (look.dot(to.normalize()) > .66 &&
                        level.clip(new ClipContext(player.getEyePosition(), feet.add(0, 1, 0),
                                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) {
                    return false; // never materialize in a nearby player's view
                }
            }
        }
        if (!audience || !walkable(level, site)) return false;
        Walker walker = Walkers.TYPE.get().create(level);
        if (walker == null) return false;
        walker.setUUID(site.uuid);
        walker.moveTo(feet.x, feet.y, feet.z, reverse ? 90 : -90, 0);
        walker.getPersistentData().putString(OWNER, site.id);
        walker.getPersistentData().putBoolean(REVERSE, !reverse);
        if (!level.noCollision(walker, walker.getBoundingBox())) return false;
        if (!level.addFreshEntity(walker)) return false;
        LogUtils.getLogger().info("GODONE_ROADSIDE_WALKER spawned site={} pos={}", site.id, end);
        return true;
    }

    private static boolean walkable(ServerLevel level, Site site) {
        for (int x = site.a.getX(); x <= site.b.getX(); x++) {
            var feet = new BlockPos(x, site.a.getY(), site.a.getZ());
            LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, feet.getZ() >> 4);
            if (chunk == null || !chunk.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                    || !chunk.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    || !chunk.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()
                    || !chunk.getFluidState(feet).isEmpty()) return false;
        }
        return true;
    }

    private static void drive(ServerLevel level, Site site, Walker walker) {
        var navigation = walker.getNavigation();
        if (!site.contains(walker.blockPosition()) || !ready(level, site)) { navigation.stop(); return; }
        boolean reverse = walker.getPersistentData().getBoolean(REVERSE);
        var goal = reverse ? site.a : site.b;
        if (walker.reached(goal)) {
            walker.getPersistentData().putBoolean(REVERSE, !reverse);
            navigation.stop();
            LogUtils.getLogger().debug("GODONE_ROADSIDE_WALKER endpoint site={} pos={}", site.id, goal);
        } else if (navigation.isDone() && walkable(level, site)) {
            var path = navigation.createPath(goal, 0);
            if (path == null || !path.canReach()) return;
            for (int i = 0; i < path.getNodeCount(); i++) if (!site.contains(path.getNodePos(i))) return;
            navigation.moveTo(path, .78);
        }
    }

    @SubscribeEvent public static void stop(ServerStoppingEvent event) { sites = List.of(); }
}
