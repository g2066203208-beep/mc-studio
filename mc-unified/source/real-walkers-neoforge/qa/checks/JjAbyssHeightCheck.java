import java.util.zip.ZipFile;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import com.google.gson.JsonParser;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.NoiseSettings;

public final class JjAbyssHeightCheck {
    public static void main(String[] args) throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.server.Bootstrap.bootStrap();
        try (var zip = new ZipFile(args[0])) {
            var dim = object(zip, "data/minecraft/dimension_type/overworld.json");
            var settings = object(zip, "data/minecraft/worldgen/noise_settings/overworld.json");
            var noise = settings.getAsJsonObject("noise");
            int top = dim.get("min_y").getAsInt() + dim.get("height").getAsInt();
            if (top != 2032 || settings.get("sea_level").getAsInt() != 63) {
                throw new AssertionError("Unexpected JJ baseline");
            }
            dim.addProperty("min_y", -320);
            dim.addProperty("height", 2352);
            dim.addProperty("logical_height", 2352);
            noise.addProperty("min_y", -320);
            noise.addProperty("height", 2352);
            var loadedDim = DimensionType.DIRECT_CODEC.parse(JsonOps.INSTANCE, dim).getOrThrow();
            var loadedNoise = NoiseSettings.CODEC.parse(JsonOps.INSTANCE, noise).getOrThrow();
            if (loadedDim.minY() != -320 || loadedDim.minY() + loadedDim.height() != top
                    || loadedNoise.minY() != loadedDim.minY() || loadedNoise.height() != loadedDim.height()) {
                throw new AssertionError("Inconsistent dimension and generation range");
            }
            System.out.printf("NeoForge dimension and noise codecs accepted [%d,%d), cellHeight=%d, seaLevel=%d%n",
                    loadedDim.minY(), top, loadedNoise.getCellHeight(), settings.get("sea_level").getAsInt());
        }
    }

    private static JsonObject object(ZipFile zip, String name) throws Exception {
        try (var in = new InputStreamReader(zip.getInputStream(zip.getEntry(name)), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject();
        }
    }
}
