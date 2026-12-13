package dev.realwalkers.territory;

import java.util.function.LongPredicate;

/** Trace the entity's position through the chunk mask without loading any world chunks. */
public final class TerritoryBoundaryTrace {
    private TerritoryBoundaryTrace() {}

    private static int chunk(double position) {
        return (int)Math.floor(position / 16.0);
    }

    /** 1 = no interception; 0..1 = stop just outside the first claimed chunk. */
    public static double allowedFraction(LongPredicate protectedChunk, double x, double z, double dx, double dz) {
        if (!(Double.isFinite(x) && Double.isFinite(z) && Double.isFinite(dx) && Double.isFinite(dz))) return 1;
        if (dx == 0 && dz == 0) return 1;
        int cx = chunk(x), cz = chunk(z), ex = chunk(x + dx), ez = chunk(z + dz);
        if (protectedChunk.test(ChunkTerritoryIndex.key(cx, cz)) || (cx == ex && cz == ez)) return 1;
        int sx = Double.compare(dx, 0), sz = Double.compare(dz, 0);
        double nextX = sx == 0 ? Double.POSITIVE_INFINITY : ((cx + (sx > 0 ? 1 : 0)) * 16.0 - x) / dx;
        double nextZ = sz == 0 ? Double.POSITIVE_INFINITY : ((cz + (sz > 0 ? 1 : 0)) * 16.0 - z) / dz;
        double strideX = sx == 0 ? Double.POSITIVE_INFINITY : 16.0 / Math.abs(dx);
        double strideZ = sz == 0 ? Double.POSITIVE_INFINITY : 16.0 / Math.abs(dz);
        for (int count = 0; cx != ex || cz != ez; count++) {
            // Normal movement visits at most a few chunks. Reject only unreasonably large motion from a mod.
            if (count >= 4096) return 0;
            double a = cx == ex ? Double.POSITIVE_INFINITY : nextX;
            double b = cz == ez ? Double.POSITIVE_INFINITY : nextZ;
            double t = Math.min(a, b);
            if (a <= b) { cx += sx; nextX += strideX; }
            if (b <= a) { cz += sz; nextZ += strideZ; }
            if (protectedChunk.test(ChunkTerritoryIndex.key(cx, cz))) {
                return Math.max(0, Math.min(1, t - 0.002 / Math.max(Math.abs(dx), Math.abs(dz))));
            }
        }
        return 1;
    }

    public static boolean isClaimed(LongPredicate protectedChunk, double x, double z) {
        return protectedChunk.test(ChunkTerritoryIndex.key(chunk(x), chunk(z)));
    }
}
