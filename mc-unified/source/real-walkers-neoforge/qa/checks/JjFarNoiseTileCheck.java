import java.io.File;
import java.util.List;
import java.util.Optional;
import dev.realwalkers.worldgen.FarTerrainTiles;
import dev.realwalkers.worldgen.JjNoiseSurface;
import dev.realwalkers.worldgen.JjInterpolatedFarSurface;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Loads the actual pinned JJ data pack into registries, not a ServerLevel or a world save. */
public class JjFarNoiseTileCheck {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        Bootstrap.bootStrap();
        var loc = new PackLocationInfo("jj-qa", Component.literal("JJ QA"), PackSource.WORLD, Optional.empty());
        var jj = new FilePackResources(loc, new FilePackResources.SharedZipFileAccess(new File(args[0])), "");
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(ServerPacksSource.createVanillaPackSource(), jj))) {
            var loaded = RegistryDataLoader.load(resources,
                RegistryLayer.createRegistryAccess().getAccessForLoading(RegistryLayer.WORLDGEN), RegistryDataLoader.WORLDGEN_REGISTRIES);
            var preset = loaded.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.NORMAL).value();
            var stem = preset.createWorldDimensions().get(LevelStem.OVERWORLD).orElseThrow();
            var dim = stem.type().value();
            if (dim.minY() != -64 || dim.height() != 2096) throw new AssertionError("JJ overrides not loaded");
            var g = (NoiseBasedChunkGenerator) stem.generator();
            var noise = RandomState.create(g.generatorSettings().value(), loaded.registryOrThrow(Registries.NOISE).asLookup(), 162601L);
            var sampler = new JjNoiseSurface(g, LevelHeightAccessor.create(dim.minY(), dim.height()), noise);
            var points = new java.util.LinkedHashMap<Long, FarTerrainTiles.Height>();
            var builder = new FarTerrainTiles.Builder((x,z) -> {
                var sample = sampler.at(x, z);
                points.put((long)x << 32 | (z & 0xffffffffL), sample);
                return sample;
            });
            long start = System.nanoTime();
            int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE, vertices = 0;
            for (var t : List.of(new FarTerrainTiles.Tile(40, 64, 4), new FarTerrainTiles.Tile(48, 64, 8),
                new FarTerrainTiles.Tile(-88, 832, 8))) {
                for (var row : builder.build(t)) for (var h : row) {
                    if (h.surface() < h.floor() || h.floor() < -64 || h.surface() > 2032)
                        throw new AssertionError("invalid surface or floor: " + h);
                    min = Math.min(min, (int) h.surface());
                    max = Math.max(max, (int) h.surface());
                    vertices++;
                }
            }
            if (max - min < 50) throw new AssertionError("not meaningful terrain");
            System.out.printf("JJ noise only: %d independent surface samples; %d tile vertices; top Y %d..%d in %.1f ms (three tiles, cold JVM); no ServerLevel, chunks or world save%n",
                builder.queryCount(), vertices, min, max, (System.nanoTime() - start) / 1e6);
            var cellSampler = new JjInterpolatedFarSurface(noise.router().finalDensity(), g.generatorSettings().value().noiseSettings(), g.getSeaLevel());
            record Trial(String name, DensityFunction density, int step) {}
            for (var trial : List.of(new Trial("initial-32", noise.router().initialDensityWithoutJaggedness(), 32),
                new Trial("final-32", noise.router().finalDensity(), 32),
                new Trial("final-16", noise.router().finalDensity(), 16),
                new Trial("final-8", noise.router().finalDensity(), 8),
                new Trial("final-4", noise.router().finalDensity(), 4), new Trial("cell-interpolated", null, 0))) {
                int[] errors = new int[points.size()];
                int i = 0, shoreMismatch = 0, over16 = 0;
                long alternative = System.nanoTime();
                for (var e : points.entrySet()) {
                    int x = (int)(e.getKey() >> 32), z = e.getKey().intValue();
                    int floor = trial.step() == 0 ? (int) cellSampler.at(x, z).floor()
                        : coarse(trial.density(), x, z, dim.minY(), dim.height(), trial.step());
                    errors[i++] = Math.abs(floor - (int)e.getValue().floor());
                    if (errors[i-1] > 16) over16++;
                    if ((floor < g.getSeaLevel()) != (e.getValue().floor() < g.getSeaLevel())) shoreMismatch++;
                }
                java.util.Arrays.sort(errors);
                System.out.printf("approx %s: %.1f ms, median error %d, P95 %d, max %d, errors>16: %d, water/land disagreements %d/%d%n",
                    trial.name(),
                    (System.nanoTime() - alternative) / 1e6, errors[errors.length/2],
                    errors[(int)(0.95*(errors.length-1))],errors[errors.length-1],over16,shoreMismatch,errors.length);
            }
            // Both methods have been warmed above; time identical ordered coordinates, with no tile cache.
            long[] exactTimes = new long[3], fastTimes = new long[3];
            int mismatch = 0;
            for (int repetition = 0; repetition < 3; repetition++) {
                long exactStart = System.nanoTime();
                long exactSum = 0;
                for (long key : points.keySet()) exactSum += (long) sampler.at((int)(key >> 32), (int)key).floor();
                exactTimes[repetition] = System.nanoTime() - exactStart;
                long fastStart = System.nanoTime();
                long fastSum = 0;
                for (long key : points.keySet()) fastSum += (long) cellSampler.at((int)(key >> 32), (int)key).floor();
                fastTimes[repetition] = System.nanoTime() - fastStart;
                if (fastSum != exactSum) throw new AssertionError("whole-surface checksums did not match");
            }
            for (var e : points.entrySet()) {
                long key = e.getKey();
                if (cellSampler.at((int)(key >> 32),(int)key).floor() != e.getValue().floor()) mismatch++;
            }
            if (mismatch != 0) throw new AssertionError("unexpected solid heights on pinned sample: " + mismatch);
            java.util.Arrays.sort(exactTimes);
            java.util.Arrays.sort(fastTimes);
            System.out.printf("warm median (3 runs, %d identical positions): native %.1f ms, cell %.1f ms; exact floor matches: %d/%d%n",
                points.size(), exactTimes[1]/1e6, fastTimes[1]/1e6, points.size()-mismatch, points.size());
        }
    }
    // Explicit approximation for measuring accuracy only; skip thin overhangs or isolated terrain.
    private static int coarse(DensityFunction density, int x, int z, int bottom, int height, int step) {
        int hi = bottom + height;
        for (int lo = hi - 1; lo >= bottom; lo -= step) {
            if (density.compute(new DensityFunction.SinglePointContext(x, lo, z)) > 0) {
                int lower = lo, upper = hi;
                while (upper - lower > 1) {
                    int center = lower + (upper - lower)/2;
                    if (density.compute(new DensityFunction.SinglePointContext(x, center, z)) > 0) lower = center;
                    else upper = center;
                }
                return lower + 1;
            }
            hi = lo;
        }
        return bottom;
    }
}
