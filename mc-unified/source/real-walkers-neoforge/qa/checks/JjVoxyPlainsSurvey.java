import java.io.File;
import java.util.List;
import java.util.Optional;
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
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Loads the actual pinned JJ data pack into registries, not a ServerLevel or a world save. */
/** Bounded, read-only QA search for a dry, level camera fixture. No server or chunk writes. */
public class JjVoxyPlainsSurvey {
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

            var p = new JjInterpolatedFarSurface(noise.router().finalDensity(),g.generatorSettings().value().noiseSettings(),g.getSeaLevel());
            int best = -1, bx=0, bz=0, by=0;
            for (int radius : new int[]{1024,2048,4096,8192}) {
              for(int z=-radius; z<=radius; z+=128) for(int x=-radius; x<=radius; x+=128) {
                if(radius>1024 && Math.max(Math.abs(x),Math.abs(z))<=radius/2) continue;
                int h=(int)p.at(x,z).floor();
                if(h<65||h>256) continue;
                var biome=g.getBiomeSource().getNoiseBiome(x>>2,(h+1)>>2,z>>2,noise.sampler());
                if(!biome.unwrapKey().orElseThrow().location().getPath().equals("plains"))continue;
                int flat=0, relief=0, dry=0;
                for(int dz=-256;dz<=256;dz+=128)for(int dx=-256;dx<=256;dx+=128){
                  int hh=(int)p.at(x+dx,z+dz).floor(); relief=Math.max(relief,Math.abs(hh-h));if(Math.abs(hh-h)<=40)flat++;if(hh>=63)dry++;
                }
                int score=flat*100 + dry*10 - relief;
                if(score>best){best=score;bx=x;bz=z;by=h;System.out.printf("CANDIDATE %d %d %d flat=%d/25 dry=%d/25 relief=%d%n",x,h,z,flat,dry,relief);}
                if(flat==25&&dry==25&&relief<30){System.out.printf("BEST %d %d %d%n",x,h,z);return;}
              }
            }
            System.out.printf("BEST %d %d %d%n",bx,by,bz);
        }
    }
}
