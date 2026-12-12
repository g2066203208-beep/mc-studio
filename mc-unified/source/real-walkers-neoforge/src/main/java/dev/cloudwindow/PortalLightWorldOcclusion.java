package dev.cloudwindow;

import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Reads only loaded receiver-world block shapes. An incomplete ray contributes no light. */
final class PortalLightWorldOcclusion implements PortalLightTransport.Occlusion {
    // First-pass CPU probe budget. A wide/far renderer needs a GPU shadow/depth path.
    private static final double MAX_RAY = 32.0;
    private static final double ENDPOINT_EPSILON = 1.0e-4;
    private final Level world;

    PortalLightWorldOcclusion(Level world) { this.world = world; }

    @Override
    public boolean blocked(PortalLightTransport.V receiver, PortalLightTransport.V opening) {
        var from = new Vec3(receiver.x(), receiver.y(), receiver.z());
        var to = new Vec3(opening.x(), opening.y(), opening.z());
        double len = from.distanceTo(to);
        if (!Double.isFinite(len) || len > MAX_RAY || len <= 2 * ENDPOINT_EPSILON) return true;
        // Omit the receiver face and the aperture plane themselves.
        var fromInset = from.lerp(to, ENDPOINT_EPSILON / len);
        var toInset = to.lerp(from, ENDPOINT_EPSILON / len);
        return BlockGetter.traverseBlocks(fromInset, toInset, world, (level, pos) -> {
            if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) return Boolean.TRUE;
            var state = level.getBlockState(pos);
            return state.canOcclude() &&
                state.getOcclusionShape(level, pos).clip(fromInset, toInset, pos) != null
                ? Boolean.TRUE : null;
        }, level -> Boolean.FALSE);
    }
}
