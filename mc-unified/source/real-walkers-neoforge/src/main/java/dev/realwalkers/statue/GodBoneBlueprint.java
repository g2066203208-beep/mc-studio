package dev.realwalkers.statue;

import java.util.ArrayList;
import java.util.List;

/** Upright vanilla player proportions, with one solid block for every model-space cell. */
public final class GodBoneBlueprint {
    public static final int HEIGHT = 32;
    public record Voxel(int x, int y, int z) {}

    private static final List<Voxel> WIDE = make(false), SLIM = make(true);

    public static List<Voxel> cells(boolean slim) { return slim ? SLIM : WIDE; }

    public static Voxel rotate(Voxel p, int yaw) {
        return switch (yaw) {
            case 0 -> p;
            case 90 -> new Voxel(-p.z - 1, p.y, p.x);
            case 180 -> new Voxel(-p.x - 1, p.y, -p.z - 1);
            case 270 -> new Voxel(p.z, p.y, -p.x - 1);
            default -> throw new IllegalArgumentException("Expected a cardinal facing");
        };
    }

    private static List<Voxel> make(boolean slim) {
        var cells = new ArrayList<Voxel>();
        cuboid(cells,-4,0,-2, 4,12,2);   // two legs sit on the same grounded plane
        cuboid(cells,-4,12,-2, 4,24,2);  // torso
        cuboid(cells,limbEdge(slim),12,-2, -4,24,2);
        cuboid(cells,4,12,-2, -limbEdge(slim),24,2);
        cuboid(cells,-4,24,-4, 4,32,4);  // head
        return List.copyOf(cells);
    }

    private static int limbEdge(boolean slim) { return slim ? -7 : -8; }

    private static void cuboid(List<Voxel> cells, int sx, int sy, int sz, int ex, int ey, int ez) {
        for (int y = sy; y < ey; y++) for (int z = sz; z < ez; z++) for (int x = sx; x < ex; x++)
            cells.add(new Voxel(x,y,z));
    }

    private GodBoneBlueprint() {}
}
