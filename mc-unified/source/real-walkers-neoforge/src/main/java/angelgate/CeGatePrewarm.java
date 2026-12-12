package angelgate;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/** A bounded trial sending real CE destination chunks before the pane is broken. */
final class CeGatePrewarm {
    private static final boolean TRIAL = Boolean.getBoolean("angelgate.cePrewarmTrial");
    private static final int PLAYERS = 2, RADIUS = 2;
    private static final int ENTER_Y = 96, LEAVE_Y = 112;
    private static final int ENTER_XZ = 24, LEAVE_XZ = 32;
    private static final Map<UUID, Lease> ACTIVE = new HashMap<>();
    private record Lease(ServerPlayer player, ResourceKey<Level> source, Object loader) {}
    private record Api(Constructor<?> ctor, Method add, Method remove) {}
    private static Api api;
    private static boolean unavailable;

    private CeGatePrewarm() {}

    static void tick(MinecraftServer server) {
        if (!TRIAL || unavailable || server.getTickCount() % 20 != 0) return;
        if (api == null && !resolve()) return;
        for (var iterator = ACTIVE.values().iterator(); iterator.hasNext();) {
            Lease lease = iterator.next();
            ServerPlayer player = server.getPlayerList().getPlayer(lease.player().getUUID());
            if (player == lease.player() && player.level().dimension().equals(lease.source())
                && eligible(player, LEAVE_XZ, LEAVE_Y)) continue;
            iterator.remove();
            remove(lease);
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (ACTIVE.size() >= PLAYERS) break;
            if (ACTIVE.containsKey(player.getUUID()) || !eligible(player, ENTER_XZ, ENTER_Y)) continue;
            ServerLevel source = player.serverLevel();
            boolean toHeaven = source.dimension().equals(Level.OVERWORLD);
            BlockPos pane = new BlockPos(0, toHeaven ? Gate.ALTITUDE : Gate.HEAVEN_FLOOR, 0);
            if (!source.hasChunkAt(pane) || !source.getBlockState(pane).is(Gate.PANE.get())) continue;
            ResourceKey<Level> target = toHeaven ? Gate.HEAVEN : Level.OVERWORLD;
            if (server.getLevel(target) == null) continue;
            try {
                Object loader = api.ctor().newInstance(target, 0, 0, RADIUS);
                Lease lease = new Lease(player, source.dimension(), loader);
                api.add().invoke(null, player, loader);
                ACTIVE.put(player.getUUID(), lease);
                Gate.LOG.info("CE_GATE_PREWARM added {} -> {} radius={} active={}",
                    source.dimension().location(), target.location(), RADIUS, ACTIVE.size());
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                stop();
                unavailable = true;
                Gate.LOG.warn("CE gate prewarm unavailable; normal CE crossing is unchanged", failure);
                return;
            }
        }
    }

    private static boolean eligible(ServerPlayer player, int horizontal, int vertical) {
        if (!player.isAlive() || player.isSpectator() || player.isCreative() || !Gate.angel(player)) return false;
        var source = player.level().dimension();
        if (!source.equals(Level.OVERWORLD) && !source.equals(Gate.HEAVEN)) return false;
        int y = source.equals(Level.OVERWORLD) ? Gate.ALTITUDE : Gate.HEAVEN_FLOOR;
        return Math.abs(player.getX() - 0.5) <= horizontal && Math.abs(player.getZ() - 0.5) <= horizontal
            && Math.abs(player.getY() - y) <= vertical;
    }

    private static boolean resolve() {
        if ("false".equalsIgnoreCase(System.getProperty("angelgate.ceBackend")) ||
            !ModList.get().getModContainerById("immersive_portals_core")
                .map(m -> "6.1.3.1".equals(m.getModInfo().getVersion().toString())).orElse(false)) {
            unavailable = true;
            return false;
        }
        try {
            Class<?> loader = Class.forName("qouteall.imm_ptl.core.chunk_loading.ChunkLoader");
            Class<?> portal = Class.forName("qouteall.imm_ptl.core.api.PortalAPI");
            api = new Api(loader.getConstructor(ResourceKey.class, int.class, int.class, int.class),
                portal.getMethod("addChunkLoaderForPlayer", ServerPlayer.class, loader),
                portal.getMethod("removeChunkLoaderForPlayer", ServerPlayer.class, loader));
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            unavailable = true;
            Gate.LOG.warn("Could not resolve verified CE loader API", failure);
            return false;
        }
    }

    private static void remove(Lease lease) {
        try {
            api.remove().invoke(null, lease.player(), lease.loader());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            Gate.LOG.warn("CE_GATE_PREWARM cleanup failed", failure);
        }
    }

    static void stop() {
        ACTIVE.values().forEach(CeGatePrewarm::remove);
        ACTIVE.clear();
    }
}
