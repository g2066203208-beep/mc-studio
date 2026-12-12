package dev.realwalkers.worldgen;

import java.util.Objects;
import java.util.concurrent.CancellationException;

/** Bounded, aligned terrain silhouette. The caller publishes only whole snapshots. */
public final class FarHorizonGrid {
    public static final int STEP = 128, REACH = 4096, INNER = 384;
    public record Key(int x, int z) {
        public Key {
            if (Math.floorMod(x, STEP) != 0 || Math.floorMod(z, STEP) != 0 ||
                Math.abs((long)x) + REACH >= 30_000_000L || Math.abs((long)z) + REACH >= 30_000_000L)
                throw new IllegalArgumentException("invalid horizon origin");
        }
    }
    public record Sample(float height, float floor, int color) {}
    @FunctionalInterface public interface Sampler { Sample at(int worldX, int worldZ); }

    private final Key key;
    private final Sample[] samples;
    private FarHorizonGrid(Key key, Sample[] samples) { this.key = key; this.samples = samples; }
    public Key key() { return key; }
    public static int side() { return REACH * 2 / STEP + 1; }
    public int worldX(int col) { return key.x() - REACH + col * STEP; }
    public int worldZ(int row) { return key.z() - REACH + row * STEP; }
    public Sample point(int col, int row) {
        Objects.checkIndex(col, side()); Objects.checkIndex(row, side());
        return samples[row * side() + col];
    }
    public static FarHorizonGrid build(Key key, Sampler fetch) {
        return build(key,null,fetch);
    }
    /** Prior must be from the same immutable seed and sampler definitions. */
    public static FarHorizonGrid build(Key key, FarHorizonGrid prior, Sampler fetch) {
        Objects.requireNonNull(key); Objects.requireNonNull(fetch);
        int side = side();
        Sample[] data = new Sample[side * side];
        for (int z = 0; z < side; ++z) {
            if (Thread.currentThread().isInterrupted()) throw new CancellationException();
            for (int x = 0; x < side; ++x) {
                int wx=key.x()-REACH+x*STEP,wz=key.z()-REACH+z*STEP;
                int ax=prior==null?-1:(wx-prior.worldX(0))/STEP,az=prior==null?-1:(wz-prior.worldZ(0))/STEP;
                Sample s = ax>=0&&ax<side&&az>=0&&az<side ? prior.point(ax,az) :
                    Objects.requireNonNull(fetch.at(wx,wz));
                if (!Float.isFinite(s.height()) || !Float.isFinite(s.floor()) || s.floor() > s.height())
                    throw new IllegalArgumentException("invalid surface sample");
                data[z * side + x] = s;
            }
        }
        return new FarHorizonGrid(key, data);
    }
    public static boolean innerCell(int dx, int dz) {
        return dx >= -INNER && dx < INNER && dz >= -INNER && dz < INNER;
    }
}
