package dev.cloudwindow;

import angelgate.PortalBridge.Aperture;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** CE owns traversal for the real pair opened by our angel gate when the verified dependency is installed. */
public final class CeHeavenBridge {
    static final String CE_MOD_ID = "immersive_portals_core";
    static final String VERIFIED_CE_VERSION = "6.1.3.1";
    private static final String BACKEND_OVERRIDE = System.getProperty("angelgate.ceBackend");
    static final boolean ENABLED = BACKEND_OVERRIDE == null ? verifiedCeInstalled()
        : Boolean.parseBoolean(BACKEND_OVERRIDE);

    private static boolean verifiedCeInstalled() {
        return ModList.get().getModContainerById(CE_MOD_ID)
            .map(container -> VERIFIED_CE_VERSION.equals(container.getModInfo().getVersion().toString()))
            .orElse(false);
    }

    private static final ResourceLocation ID = ResourceLocation.parse("immersive_portals:portal");
    private static final Map<UUID, Opening> OPENINGS = new HashMap<>();
    private record Opening(ServerLevel heaven, Vec3 plane, Entity outward, Entity inward) {}
    private record RecentArrival(Method managerOf, Method recent) {
        boolean matches(ServerLevel level, Entity entity) throws ReflectiveOperationException {
            Object manager = managerOf.invoke(null, level.getServer());
            return Boolean.TRUE.equals(recent.invoke(manager, entity, 8L));
        }
    }
    private static RecentArrival recentArrival;
    private static boolean recentUnavailable;

    /** The legacy floor remains active outside the exact CE opening and its landing buffer. */
    public static boolean ownsHeavenSeam(Entity entity) {
        if (!ENABLED || !(entity.level() instanceof ServerLevel level)
            || !level.dimension().equals(angelgate.Gate.HEAVEN) || !level.getServer().isSameThread()) return false;
        for (Opening opening : OPENINGS.values()) {
            var p = opening.plane();
            if (opening.heaven() == level && !opening.outward().isRemoved() && !opening.inward().isRemoved()
                && Math.abs(entity.getX() - p.x) < 0.72 && Math.abs(entity.getZ() - p.z) < 0.72) {
                double relativeY = entity.getY() - p.y;
                if (Math.abs(relativeY) < 2.75) return true;
                // CE moves the eye across the plane. The player's feet can be below the
                // legacy threshold for the first motion ticks; only extend CE's own handoff.
                if (relativeY > -12.0 && relativeY < -2.75 && isRecentCeArrival(level, entity)) return true;
            }
        }
        return false;
    }
    private CeHeavenBridge() {}

    private static boolean isRecentCeArrival(ServerLevel level, Entity entity) {
        if (recentUnavailable) return false;
        try {
            if (recentArrival == null) {
                Class<?> type = Class.forName("qouteall.imm_ptl.core.teleportation.ServerTeleportationManager");
                recentArrival = new RecentArrival(type.getMethod("of", net.minecraft.server.MinecraftServer.class),
                    type.getMethod("isJustTeleported", Entity.class, long.class));
            }
            return recentArrival.matches(level, entity);
        } catch (ReflectiveOperationException | LinkageError failure) {
            recentUnavailable = true;
            org.slf4j.LoggerFactory.getLogger("ce_heaven_portal")
                .warn("CE arrival observer unavailable; keeping the original geometric floor guard", failure);
            return false;
        }
    }

    static Runnable open(Aperture gate) {
        ServerLevel source = gate.source();
        ServerLevel target = source.getServer().getLevel(gate.dimension());
        if (!source.getServer().isSameThread() || target == null || OPENINGS.containsKey(gate.owner())) {
            throw new IllegalStateException("CE gate needs a live destination and one opening per angel");
        }
        Entity outward = null;
        Entity inward = null;
        try {
            var type = BuiltInRegistries.ENTITY_TYPE.getOptional(ID).orElseThrow(
                () -> new IllegalStateException("Immersive Portals CE dependency is not loaded"));
            outward = type.create(source);
            if (outward == null) throw new IllegalStateException("CE could not allocate a portal entity");
            Class<?> portal = Class.forName("qouteall.imm_ptl.core.portal.Portal");
            Class<?> api = Class.forName("qouteall.imm_ptl.core.api.PortalAPI");
            if (!portal.isInstance(outward)) throw new IllegalStateException("Unexpected CE portal registry type");
            // Use the crossed pane plane in each dimension, not the legacy arrival offset.
            Vec3 remote = Vec3.atLowerCornerOf(BlockPos.containing(gate.destination()))
                .add(0.5, 0.125, 0.5);
            int paneY = source.dimension() == net.minecraft.world.level.Level.OVERWORLD
                ? angelgate.Gate.HEAVEN_FLOOR : angelgate.Gate.ALTITUDE;
            remote = new Vec3(remote.x, paneY + 0.125, remote.z);
            outward.setPos(gate.origin().x, gate.origin().y, gate.origin().z);
            set(portal, outward, "setAxisW", Vec3.class, gate.horizontal());
            set(portal, outward, "setAxisH", Vec3.class, gate.vertical());
            set(portal, outward, "setWidth", double.class, 1.0);
            set(portal, outward, "setHeight", double.class, 1.0);
            set(portal, outward, "setDestDim", ResourceKey.class, gate.dimension());
            set(portal, outward, "setDestination", Vec3.class, remote);
            Method reverse = api.getMethod("createReversePortal", portal);
            inward = (Entity) reverse.invoke(null, outward);
            if (inward == null || inward.level() != target || !source.addFreshEntity(outward) || !target.addFreshEntity(inward)) {
                throw new IllegalStateException("CE did not publish both sides of the cloud gate");
            }
            org.slf4j.LoggerFactory.getLogger("ce_heaven_portal").info(
                "CE_HEAVEN_PORTAL opened {} -> {} via actual angel gate; selected={}",
                source.dimension().location(), target.dimension().location(),
                BACKEND_OVERRIDE == null ? "installed-verified-default" : "explicit-override");
            boolean sourceIsHeaven = source.dimension().equals(angelgate.Gate.HEAVEN);
            var opening = new Opening(sourceIsHeaven ? source : target,
                sourceIsHeaven ? gate.origin() : remote, outward, inward);
            OPENINGS.put(gate.owner(), opening);
            return () -> {
                OPENINGS.remove(gate.owner(), opening);
                opening.outward().discard();
                opening.inward().discard();
            };
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            if (inward != null) inward.discard();
            if (outward != null) outward.discard();
            throw new IllegalStateException("CE cloud gate could not open; native crossing was not started", failure);
        }
    }

    private static void set(Class<?> portal, Entity entity, String name, Class<?> type, Object value)
        throws ReflectiveOperationException {
        portal.getMethod(name, type).invoke(entity, value);
    }
}
