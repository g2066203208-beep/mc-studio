package dev.realwalkers.worldgen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A read-only surface-LOD grid. It has no world, chunk tickets or Voxy cache access. */
public final class FarTerrainTiles {
    public static final int CELLS = 8;
    private static final int BLOCKS_PER_CHUNK = 16;
    private static final int COARSEST = 8;
    private FarTerrainTiles() {}

    public record Tile(int chunkX, int chunkZ, int width) {
        public Tile {
            if ((width != 1 && width != 2 && width != 4 && width != 8)
                    || Math.floorMod(chunkX, width) != 0 || Math.floorMod(chunkZ, width) != 0
                    || Math.abs((long) chunkX) > 2_000_000 || Math.abs((long) chunkZ) > 2_000_000)
                throw new IllegalArgumentException("unaligned terrain tile");
        }
    }

    public record Height(double surface, double floor) {}
    @FunctionalInterface public interface HeightQuery {
        /** First unoccupied Y above the surface and above the solid ocean floor. */
        Height at(int blockX, int blockZ);
    }

    /** 360-degree square, excluding every column in the real near ring. */
    public static List<Tile> plan(int x, int z, int near, int far) {
        if (near < 0 || near >= far || far > 128 || Math.abs((long) x) > 1_875_000
                || Math.abs((long) z) > 1_875_000)
            throw new IllegalArgumentException("invalid terrain preview bounds");
        var out = new ArrayList<Tile>();
        for (int tx = aligned(x - far); tx <= x + far; tx += COARSEST)
            for (int tz = aligned(z - far); tz <= z + far; tz += COARSEST)
                add(out, new Tile(tx, tz, COARSEST), x, z, near, far);
        // Fill visible gaps just outside the real chunks before the horizon.
        out.sort(Comparator.comparingInt((Tile t) -> minDistance(t, x, z))
            .thenComparingInt(Tile::chunkX).thenComparingInt(Tile::chunkZ));
        return List.copyOf(out);
    }

    private static int aligned(int value) { return Math.floorDiv(value, COARSEST) * COARSEST; }

    private static int minDistance(Tile t, int x, int z) {
        return Math.max(axisMin(t.chunkX, t.width, x), axisMin(t.chunkZ, t.width, z));
    }

    private static int axisMin(int start, int width, int p) {
        return Math.max(0, Math.max(start - p, p - (start + width - 1)));
    }

    private static int maxDistance(Tile t, int x, int z) {
        return Math.max(Math.max(Math.abs(t.chunkX - x), Math.abs(t.chunkX + t.width - 1 - x)),
            Math.max(Math.abs(t.chunkZ - z), Math.abs(t.chunkZ + t.width - 1 - z)));
    }

    private static void add(List<Tile> out, Tile t, int x, int z, int near, int far) {
        int min = minDistance(t, x, z), max = maxDistance(t, x, z);
        if (min > far || max <= near) return;
        int width = min <= near + 3 ? 1 : min <= near + 10 ? 2 : min <= near + 24 ? 4 : COARSEST;
        if (t.width == 1 || (min > near && max <= far && t.width <= width)) {
            out.add(t);
            return;
        }
        int half = t.width / 2;
        for (int i = 0; i < 2; ++i)
            for (int j = 0; j < 2; ++j)
                add(out, new Tile(t.chunkX + i * half, t.chunkZ + j * half, half), x, z, near, far);
    }

    /**
     * Reuse actual height queries between adjacent tiles, only within this builder
     * (the caller creates a new builder when changing seed/dimension). Edges all
     * use the same straight profile between globally aligned 16-block anchors.
     */
    public static final class Builder {
        private final HeightQuery query;
        private final Map<Long, Height> samples = new HashMap<>();
        public Builder(HeightQuery query) { this.query = java.util.Objects.requireNonNull(query); }
        public int queryCount() { return samples.size(); }
        public Height[][] build(Tile t) {
            int ox = t.chunkX * BLOCKS_PER_CHUNK, oz = t.chunkZ * BLOCKS_PER_CHUNK;
            int step = t.width * BLOCKS_PER_CHUNK / CELLS;
            var result = new Height[CELLS + 1][CELLS + 1];
            for (int i = 0; i <= CELLS; ++i)
                for (int j = 0; j <= CELLS; ++j) {
                    int x = ox + i * step, z = oz + j * step;
                    if (i == 0 || i == CELLS) result[i][j] = edge(x, z, true);
                    else if (j == 0 || j == CELLS) result[i][j] = edge(x, z, false);
                    else result[i][j] = sample(x, z);
                }
            return result;
        }
        private Height sample(int x, int z) {
            long key = (long) x << 32 | (z & 0xffffffffL);
            return samples.computeIfAbsent(key, unused -> query.at(x, z));
        }
        private Height edge(int x, int z, boolean alongZ) {
            int axis = alongZ ? z : x;
            int q = Math.floorMod(axis, BLOCKS_PER_CHUNK);
            if (q == 0) return sample(x, z);
            Height a = alongZ ? sample(x, z - q) : sample(x - q, z);
            Height b = alongZ ? sample(x, z - q + BLOCKS_PER_CHUNK) : sample(x - q + BLOCKS_PER_CHUNK, z);
            double w = q / (double) BLOCKS_PER_CHUNK;
            return new Height(a.surface + w * (b.surface - a.surface), a.floor + w * (b.floor - a.floor));
        }
    }
}
