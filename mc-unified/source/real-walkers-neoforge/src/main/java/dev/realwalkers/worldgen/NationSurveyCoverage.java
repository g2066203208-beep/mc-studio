package dev.realwalkers.worldgen;

import dev.realwalkers.worldgen.NationLayoutPlanner.Cell;
import dev.realwalkers.worldgen.NationLayoutPlanner.Ground;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Bounded, world-specific observations; a route must recheck physical blocks before construction. */
final class NationSurveyCoverage extends SavedData {
    private static final int CAPACITY = 16_384;
    private static final Factory<NationSurveyCoverage> FACTORY =
        new Factory<>(NationSurveyCoverage::new, NationSurveyCoverage::load);
    private final LinkedHashMap<Cell, Ground> cells = new LinkedHashMap<>();

    static NationSurveyCoverage get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "realwalkers_nation_survey_coverage");
    }
    void record(Map<Cell, Ground> observed) {
        if (observed.isEmpty()) return;
        observed.entrySet().stream().sorted(Map.Entry.comparingByKey(
            java.util.Comparator.comparingInt(Cell::x).thenComparingInt(Cell::z))).forEach(entry -> {
                cells.remove(entry.getKey());
                cells.put(entry.getKey(), entry.getValue());
            });
        while (cells.size() > CAPACITY) {
            var oldest = cells.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
        setDirty();
    }
    Map<Cell, Ground> snapshot() { return Map.copyOf(cells); }
    Map<Cell, Ground> window(Cell center, int radius) {
        var answer = new HashMap<Cell, Ground>();
        cells.forEach((cell, ground) -> {
            if (Math.abs((long) cell.x() - center.x()) <= radius
                    && Math.abs((long) cell.z() - center.z()) <= radius) answer.put(cell, ground);
        });
        return Map.copyOf(answer);
    }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        int[] data = new int[cells.size() * 4];
        int i = 0;
        for (var entry : cells.entrySet()) {
            var cell = entry.getKey(); var ground = entry.getValue();
            data[i++] = cell.x(); data[i++] = cell.z(); data[i++] = ground.elevation();
            data[i++] = (int) Math.round(ground.buildableFraction() * 25) << 2
                | (ground.dry() ? 2 : 0) | (ground.clear() ? 1 : 0);
        }
        tag.putInt("Format", 1);
        tag.putIntArray("Cells", data);
        return tag;
    }
    static NationSurveyCoverage load(CompoundTag tag, HolderLookup.Provider registries) {
        var coverage = new NationSurveyCoverage();
        if (tag.getInt("Format") != 1) return coverage;
        int[] data = tag.getIntArray("Cells");
        if (data.length % 4 != 0 || data.length > CAPACITY * 4) return coverage;
        for (int i = 0; i < data.length; i += 4) {
            int x = data[i], z = data[i+1], elevation = data[i+2], flags = data[i+3];
            if (Math.abs((long) x) > 1_875_000 || Math.abs((long) z) > 1_875_000
                || flags < 0 || flags > 103) continue;
            coverage.cells.put(new Cell(x,z),
                new Ground(elevation,(flags >> 2)/25d,(flags & 2)!=0,(flags & 1)!=0));
        }
        return coverage;
    }
}
