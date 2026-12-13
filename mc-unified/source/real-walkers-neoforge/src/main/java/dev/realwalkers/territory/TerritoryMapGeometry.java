package dev.realwalkers.territory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Read-only first-party geometry for one dimension, with no renderer or mod dependencies. */
public final class TerritoryMapGeometry {
    /** Endpoints in block coordinates; sideA is west for vertical, north for horizontal. */
    public record Border(int x1, int z1, int x2, int z2, String sideA, String sideB) {}

    private final Map<Long, String> owners;
    private final List<Border> borders;

    private TerritoryMapGeometry(Map<Long, String> owners, List<Border> borders) {
        this.owners = Map.copyOf(owners);
        this.borders = List.copyOf(borders);
    }

    public static TerritoryMapGeometry fromOutlines(Map<String, List<String>> outlines) {
        if (outlines.size() > 64) throw new IllegalArgumentException("too many territory outlines");
        var owners = new HashMap<Long, String>();
        for (var entry : outlines.entrySet()) {
            var faction = Objects.requireNonNull(entry.getKey());
            if (faction.isBlank()) throw new IllegalArgumentException("blank faction");
            for (long key : ChunkTerritoryIndex.decode(entry.getValue())) {
                if (owners.putIfAbsent(key, faction) != null)
                    throw new IllegalArgumentException("overlapping territory outlines");
            }
        }

        var borders = new ArrayList<Border>();
        for (var entry : owners.entrySet()) {
            long key = entry.getKey();
            int x = (int) (key >> 32), z = (int) key;
            String here = entry.getValue();
            String east = owners.get(ChunkTerritoryIndex.key(x + 1, z));
            String south = owners.get(ChunkTerritoryIndex.key(x, z + 1));
            // Draw each shared border from its western or northern owner only.
            if (!here.equals(east)) borders.add(vertical(x + 1, z, here, east));
            if (!here.equals(south)) borders.add(horizontal(x, z + 1, here, south));
            if (!owners.containsKey(ChunkTerritoryIndex.key(x - 1, z)))
                borders.add(vertical(x, z, null, here));
            if (!owners.containsKey(ChunkTerritoryIndex.key(x, z - 1)))
                borders.add(horizontal(x, z, null, here));
        }
        borders.sort(Comparator.comparingInt(Border::x1).thenComparingInt(Border::z1)
            .thenComparingInt(Border::x2).thenComparingInt(Border::z2));
        return new TerritoryMapGeometry(owners, borders);
    }

    private static Border vertical(int x, int z, String west, String east) {
        return new Border(x * 16, z * 16, x * 16, (z + 1) * 16, west, east);
    }

    private static Border horizontal(int x, int z, String north, String south) {
        return new Border(x * 16, z * 16, (x + 1) * 16, z * 16, north, south);
    }

    public String ownerAtBlock(int x, int z) { return owners.get(ChunkTerritoryIndex.key(x >> 4, z >> 4)); }
    public int chunkCount() { return owners.size(); }
    public List<Border> borders() { return borders; }
}
