package dev.realwalkers.territory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class TerritoryMapGeometryCheck {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    public static void main(String[] args) throws Exception {
        var west = List.of("-32 -16 -16 -16",
            "-16 -16 0 -16", "-32 0 -16 0", "-16 0 0 0", "-32 -16 -32 0", "0 -16 0 0");
        var east = List.of("0 -16 16 -16", "0 0 16 0", "0 -16 0 0", "16 -16 16 0");
        var shape = TerritoryMapGeometry.fromOutlines(Map.of("west", west, "east", east));
        check(shape.chunkCount() == 3 && shape.borders().size() == 9, "internal seam removed, shared edge once");
        check(Objects.equals(shape.ownerAtBlock(-1, -1), "west"), "negative coordinate floor");
        check(Objects.equals(shape.ownerAtBlock(0, -1), "east"), "boundary ownership");
        check(shape.ownerAtBlock(-33, -1) == null, "wild");
        var shared = new TerritoryMapGeometry.Border(0, -16, 0, 0, "west", "east");
        check(shape.borders().stream().filter(shared::equals).count() == 1, "shared edge sides");
        try {
            TerritoryMapGeometry.fromOutlines(Map.of("a", east, "b", east));
            throw new AssertionError("overlap accepted");
        } catch (IllegalArgumentException expected) {}
        if (args.length == 1) {
            var root = Path.of(args[0]);
            var live = TerritoryMapGeometry.fromOutlines(Map.of(
                "village", Files.readAllLines(root.resolve("village-territory.edges")),
                "mechanical", Files.readAllLines(root.resolve("mechanical-territory.edges"))));
            check(live.chunkCount() == 749, "actual original ownership counts");
            System.out.printf("Original edge files: %d chunks, %d boundary segments%n",live.chunkCount(),live.borders().size());
        }
        System.out.println("Passed: ownership, negative coordinates, internal and shared edges, overlap rejection");
    }
}
