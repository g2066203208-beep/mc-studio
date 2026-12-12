package dev.realwalkers.worldgen;

/**
 * A local cut profile for a verified offshore site. Pure geometry: no chunk loading,
 * no writes to saved terrain and no dependency on JJ's implementation.
 */
public record AbyssBasinProfile(int centerX, int centerZ, int radiusX, int radiusZ) {
    public static final int SHELF_DEPTH = 60;
    public static final int BASIN_DEPTH = 210;
    public static final int TRENCH_DEPTH = 340;
    public static final int BEDROCK_CLEARANCE = 16;

    public AbyssBasinProfile {
        if (radiusX < 256 || radiusZ < 128) {
            throw new IllegalArgumentException("The outer basin must leave room for a gradual shelf");
        }
    }

    /**
     * Only lower an existing submerged seabed in columns approved by an offshore survey.
     * Callers must exclude land, disconnected underground water and existing chunks.
     * waterY is the actual Y of the top water block, not the generator's sea_level.
     */
    public int targetFloor(int x, int z, int waterY, int existingFloorY, int minY,
                           boolean surveyedOpenOcean) {
        if (!surveyedOpenOcean || existingFloorY >= waterY) return existingFloorY;
        double u = (x - (double) centerX) / radiusX;
        double v = (z - (double) centerZ) / radiusZ;
        double distance = Math.hypot(u, v);
        if (distance >= 1.0) return existingFloorY;

        // Start blending at the current local floor so the outer edge has no cliff.
        double localDepth = waterY - (double) existingFloorY;
        double depth;
        if (distance >= 0.76) {
            depth = blend(localDepth, SHELF_DEPTH, (1.0 - distance) / 0.24);
        } else if (distance >= 0.36) {
            depth = blend(SHELF_DEPTH, BASIN_DEPTH, (0.76 - distance) / 0.40);
        } else {
            // A narrower elongated trench within the body of the basin.
            double trenchDistance = Math.hypot(u / 0.32, v / 0.12);
            depth = blend(BASIN_DEPTH, TRENCH_DEPTH, 1.0 - trenchDistance);
        }
        int shapedFloor = waterY - (int) Math.round(depth);
        return Math.min(existingFloorY, Math.max(minY + BEDROCK_CLEARANCE, shapedFloor));
    }

    public static boolean hasRequiredDepth(int waterY, int minY) {
        return (long) waterY - minY >= TRENCH_DEPTH + BEDROCK_CLEARANCE;
    }

    private static double blend(double a, double b, double t) {
        double c = Math.max(0.0, Math.min(1.0, t));
        return a + (b - a) * c * c * (3.0 - 2.0 * c);
    }
}
