package dev.realwalkers.worldgen;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;

/** Native noise-only height queries. No getChunk, generation tickets, or saved-world writes. */
public record JjNoiseSurface(NoiseBasedChunkGenerator generator, LevelHeightAccessor height, RandomState random)
        implements FarTerrainTiles.HeightQuery {
    public static JjNoiseSurface from(ServerLevel level) {
        if (level.getChunkSource().getGenerator().getClass() != NoiseBasedChunkGenerator.class)
            throw new IllegalArgumentException("only the native noise generator is supported");
        return new JjNoiseSurface((NoiseBasedChunkGenerator) level.getChunkSource().getGenerator(),
            LevelHeightAccessor.create(level.getMinBuildHeight(), level.getHeight()),
            level.getChunkSource().randomState());
    }

    @Override public FarTerrainTiles.Height at(int x, int z) {
        int floor = generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, height, random);
        // The surface query only adds useful information below the generator's sea level.
        int surface = floor >= generator.getSeaLevel() ? floor
            : generator.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, height, random);
        return new FarTerrainTiles.Height(surface, floor);
    }
}
