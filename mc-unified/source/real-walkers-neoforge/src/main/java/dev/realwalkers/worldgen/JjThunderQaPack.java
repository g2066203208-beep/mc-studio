package dev.realwalkers.worldgen;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/** Makes the pinned, unmodified external pack available for explicit selection in a new QA world. */
public final class JjThunderQaPack {
    private static final String SHA256 = "cb8a4ae6346a951992e028372603e46742c2538224bfd454a96f15c6f1f37475";
    private JjThunderQaPack() {}

    public static void register(AddPackFindersEvent event) {
        if (!NationSurvey.ENABLED || event.getPackType() != PackType.SERVER_DATA) return;
        String path = System.getProperty("realwalkers.jjThunderQaPack");
        if (path == null || path.isBlank()) return;
        event.addRepositorySource(available -> {
            try {
                Path file = Path.of(path);
                if (!Files.isRegularFile(file) || Files.size(file) > 4_000_000L) {
                    throw new IllegalArgumentException("Expected the pinned JJThunder datapack file");
                }
                String actual = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
                if (!SHA256.equals(actual)) throw new IllegalArgumentException("JJThunder datapack checksum mismatch");
                var location = new PackLocationInfo("realwalkers_jjthunder_qa",
                    Component.literal("JJThunder 0.4.0 (new-world QA)"), PackSource.DEFAULT, Optional.empty());
                var pack = Pack.readMetaAndCreate(location, new FilePackResources.FileResourcesSupplier(file),
                    PackType.SERVER_DATA, new PackSelectionConfig(false, Pack.Position.TOP, false));
                if (pack == null) throw new IllegalArgumentException("JJThunder datapack metadata was not accepted");
                available.accept(pack);
                LogUtils.getLogger().info("[Nation QA] Verified JJThunder is available for explicit selection.");
            } catch (java.io.IOException | java.security.GeneralSecurityException | RuntimeException error) {
                LogUtils.getLogger().warn("JJThunder QA datapack was not registered", error);
            }
        });
    }
}
