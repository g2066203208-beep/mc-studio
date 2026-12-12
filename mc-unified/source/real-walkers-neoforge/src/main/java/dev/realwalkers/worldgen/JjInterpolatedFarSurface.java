package dev.realwalkers.worldgen;

import java.util.Objects;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseSettings;

/**
 * Far-only accelerator for a known, globally interpolated JJ noise router.
 * The caller must verify it is using the pinned JJ rule before opting in.
 * Deliberately excludes aquifers, decorations and structuring; never authoritative.
 */
public record JjInterpolatedFarSurface(DensityFunction density, NoiseSettings geometry, int seaLevel)
        implements FarTerrainTiles.HeightQuery {
    public JjInterpolatedFarSurface {
        Objects.requireNonNull(density);
        Objects.requireNonNull(geometry);
        int cellHeight = geometry.getCellHeight();
        if (Math.floorMod(geometry.minY(), cellHeight) != 0 || geometry.height() % cellHeight != 0)
            throw new IllegalArgumentException("noise shape does not align with cells");
    }

    @Override public FarTerrainTiles.Height at(int x, int z) {
        int floor = solidTop(x, z);
        return new FarTerrainTiles.Height(Math.max(seaLevel, floor), floor);
    }

    private int solidTop(int x, int z) {
        int h = geometry.getCellHeight();
        int w = geometry.getCellWidth();
        int x0 = Math.floorDiv(x, w) * w, z0 = Math.floorDiv(z, w) * w;
        double u = (x-x0)/(double)w, v = (z-z0)/(double)w;
        int minY = geometry.minY(), top = minY + geometry.height();
        double above = atLayer(x0, z0, top, w, u, v);
        // Native density is linear in a cell at fixed X/Z. Endpoints tell us whether
        // any solid point can exist in that cell; never skip it on a coarse guess.
        for (int y = top - h; y >= minY; y -= h) {
            double below = atLayer(x0, z0, y, w, u, v);
            if (above > 0 || below > 0) {
                for (int j = h - 1; j >= 0; --j)
                    if (lerp(below, above, j/(double)h) > 0) return y + j + 1;
            }
            above = below;
        }
        return minY;
    }

    private double atLayer(int x, int z, int y, int w, double u, double v) {
        double a = point(x, y, z);
        double b = u == 0 ? a : lerp(a, point(x+w, y, z), u);
        if (v == 0) return b;
        double c = point(x, y, z+w);
        double d = u == 0 ? c : lerp(c, point(x+w, y, z+w), u);
        return lerp(b, d, v);
    }
    private double point(int x, int y, int z) {
        return density.compute(new DensityFunction.SinglePointContext(x,y,z));
    }
    private static double lerp(double a, double b, double fraction) {
        return a + (b - a) * fraction;
    }
}
