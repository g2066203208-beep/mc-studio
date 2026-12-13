package dev.realwalkers.territory;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Native shared Atlas pins for explicit, validated faction landmarks; preserves player pins. */
@EventBusSubscriber(modid = "realwalkers")
public final class AtlasNationLandmarks {
    private static final String ATLAS_API = "dev.tysontheember.embersatlas.server.GlobalMarkers";
    private record Pin(String name, BlockPos pos, int color, String icon) {}
    private AtlasNationLandmarks() {}

    @SubscribeEvent
    public static void load(ServerStartedEvent event) {
        if (!Boolean.getBoolean("godone.atlasNationLandmarks") || !ModList.get().isLoaded("embersatlas")) return;
        MinecraftServer server = event.getServer();
        Path data = server.getWorldPath(LevelResource.ROOT).resolve("data");
        Path manifest = data.resolve("godone-atlas-nation-landmarks.tsv");
        if (!Files.isRegularFile(manifest)) return;
        try {
            var pins = read(manifest, data, server);
            var api = Class.forName(ATLAS_API);
            Method list = api.getMethod("list", MinecraftServer.class);
            var existing = new HashMap<String, Object>();
            for (Object marker : (List<?>) list.invoke(null, server)) {
                existing.put(name(marker), marker);
            }
            var add = api.getMethod("add", MinecraftServer.class, String.class, ResourceLocation.class,
                    BlockPos.class, int.class, String.class, int.class);
            for (var pin : pins) {
                if (existing.containsKey(pin.name())) {
                    if (!matches(pin, existing.get(pin.name()))) {
                        LogUtils.getLogger().warn("Godone Atlas skipped existing landmark with same name: {}", pin.name());
                    }
                    continue;
                }
                if (!(Boolean) add.invoke(null, server, pin.name(), Level.OVERWORLD.location(), pin.pos(), pin.color(), pin.icon(), 0)) {
                    throw new IllegalStateException("Atlas rejected landmark " + pin.name());
                }
            }
            var verified = new HashSet<String>();
            for (Object marker : (List<?>) list.invoke(null, server)) {
                for (var pin : pins) if (matches(pin, marker)) verified.add(pin.name());
            }
            LogUtils.getLogger().info("GODONE_ATLAS_LANDMARKS verified={}/{} names={}", verified.size(), pins.size(), verified);
        } catch (Exception | LinkageError ex) {
            LogUtils.getLogger().warn("Godone Atlas landmark registration could not be verified", ex);
        }
    }

    private static List<Pin> read(Path manifest, Path data, MinecraftServer server) throws Exception {
        if (Files.size(manifest) > 16_384) throw new IllegalArgumentException("landmark manifest size");
        var pins = new ArrayList<Pin>();
        var names = new HashSet<String>();
        var territories = new HashSet<String>();
        for (String line : Files.readAllLines(manifest)) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] c = line.split("\t", -1);
            if (c.length != 7 || pins.size() >= 32 || !c[0].matches("[a-z][a-z0-9_-]{0,40}")
                    || c[1].isBlank() || c[1].length() > 64 || !c[5].matches("[0-9a-fA-F]{6}")
                    || !territories.add(c[0]) || !names.add(c[1])) {
                throw new IllegalArgumentException("landmark manifest invalid");
            }
            Path outline = data.resolve(c[0] + "-territory.edges");
            if (Files.size(outline) > 2_000_000) throw new IllegalArgumentException("territory source size");
            var pos = new BlockPos(Integer.parseInt(c[2]), Integer.parseInt(c[3]), Integer.parseInt(c[4]));
            if (server.overworld().isOutsideBuildHeight(pos)
                    || !ChunkTerritoryIndex.decode(Files.readAllLines(outline))
                            .contains(ChunkTerritoryIndex.key(pos.getX() >> 4, pos.getZ() >> 4))) {
                throw new IllegalArgumentException("landmark is outside its own territory");
            }
            var icon = ResourceLocation.parse(c[6]);
            if (!(icon.getNamespace().equals("embersatlas") || icon.equals(ResourceLocation.parse("realwalkers:nation_emerald")))) {
                throw new IllegalArgumentException("unsupported landmark icon " + icon);
            }
            pins.add(new Pin(c[1], pos, Integer.parseInt(c[5], 16), icon.toString()));
        }
        return List.copyOf(pins);
    }

    private static String name(Object marker) throws ReflectiveOperationException {
        return (String) marker.getClass().getMethod("name").invoke(marker);
    }

    private static boolean matches(Pin pin, Object marker) throws ReflectiveOperationException {
        Class<?> type = marker.getClass();
        return pin.name().equals(name(marker))
                && Level.OVERWORLD.location().toString().equals(type.getMethod("dimension").invoke(marker))
                && (Integer) type.getMethod("x").invoke(marker) == pin.pos().getX()
                && (Integer) type.getMethod("y").invoke(marker) == pin.pos().getY()
                && (Integer) type.getMethod("z").invoke(marker) == pin.pos().getZ()
                && (Integer) type.getMethod("color").invoke(marker) == pin.color()
                && pin.icon().equals(type.getMethod("icon").invoke(marker))
                && (Long) type.getMethod("end").invoke(marker) == 0;
    }
}
