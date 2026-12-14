package dev.aeroprobe;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Deterministic ore accents for verified native rock in the dwarf cavern. */
final class DwarfOreVeins {
    private DwarfOreVeins() {}

    /**
     * Selects a replacement for one eligible native-rock block; never edits the world.
     * Caller owns the district mask, protected positions and proof that a plain rock is natural.
     */
    static BlockState oreAt(int x, int y, int z, BlockState old, long seed) {
        if (old == null || !(old.is(Blocks.STONE) || old.is(Blocks.TUFF)
                || old.is(Blocks.DEEPSLATE)) || !old.getFluidState().isEmpty()) return null;

        // One jittered, oriented vein per active cell. Max radius plus jitter fits its
        // cell; no seam clipping, neighbour searches, RNG objects or block-position allocations.
        int cx = Math.floorDiv(x, 16), cy = Math.floorDiv(y, 11), cz = Math.floorDiv(z, 16);
        long v = mix(seed ^ (cx * 0xD6E8FEB86659FD93L)
                          ^ (cy * 0xA5A3564E27F8862BL)
                          ^ (cz * 0x9E3779B97F4A7C15L));
        if ((v & 7L) < 2) return null;
        int dx = Math.floorMod(x, 16) - (6 + (int)((v >>> 3) & 3));
        int dy = Math.floorMod(y, 11) - (4 + (int)((v >>> 5) & 3));
        int dz = Math.floorMod(z, 16) - (6 + (int)((v >>> 7) & 3));
        int form = (int)((v >>> 9) & 3);
        int along = form == 0 ? dx : form == 1 ? dz : dx + (form == 2 ? dz : -dz);
        int across = form == 0 ? dz : form == 1 ? dx : dx - (form == 2 ? dz : -dz);
        int rise = (v & 2048L) == 0 ? dy * 3 - along : dy * 3 + along;
        int distance = along*along*(form < 2 ? 3 : 2)
                + across*across*(form < 2 ? 16 : 12) + rise*rise*2;
        if (distance > (form < 2 ? 71 : 85)) return null;
        long grain = mix(v ^ (dx * 0xBF58476D1CE4E5B9L)
                           ^ (dy * 0x94D049BB133111EBL) ^ (dz * 0xD1342543DE82EF95L));
        if ((grain & 7L) >= (distance < 36 ? 7 : 5)) return null;

        // The custom world's cavern is elevated: strata are relative to its city,
        // not to the original Overworld's global diamond-distribution elevations.
        int veinY = cy * 11 + 4 + (int)((v >>> 5) & 3);
        int depthY = veinY + (int)((v >>> 12) & 7) - 3;
        int pick = (int)Long.remainderUnsigned(v >>> 16, 100);
        boolean dark = !old.is(Blocks.STONE);
        if (depthY >= 212) {
            if (pick < 36) return (dark ? Blocks.DEEPSLATE_COAL_ORE : Blocks.COAL_ORE).defaultBlockState();
            if (pick < 69) return (dark ? Blocks.DEEPSLATE_COPPER_ORE : Blocks.COPPER_ORE).defaultBlockState();
            return (dark ? Blocks.DEEPSLATE_IRON_ORE : Blocks.IRON_ORE).defaultBlockState();
        }
        if (pick < 32) return (dark ? Blocks.DEEPSLATE_IRON_ORE : Blocks.IRON_ORE).defaultBlockState();
        if (pick < 62) return (dark ? Blocks.DEEPSLATE_REDSTONE_ORE : Blocks.REDSTONE_ORE).defaultBlockState();
        if (pick < 83) return (dark ? Blocks.DEEPSLATE_GOLD_ORE : Blocks.GOLD_ORE).defaultBlockState();
        if (pick < 92) return (dark ? Blocks.DEEPSLATE_LAPIS_ORE : Blocks.LAPIS_ORE).defaultBlockState();
        if (depthY <= 207 && pick >= 98 && distance < 16 && (grain & 16L) == 0) {
            return (dark ? Blocks.DEEPSLATE_DIAMOND_ORE : Blocks.DIAMOND_ORE).defaultBlockState();
        }
        return null;
    }

    private static long mix(long n) {
        n = (n ^ (n >>> 30)) * 0xBF58476D1CE4E5B9L;
        n = (n ^ (n >>> 27)) * 0x94D049BB133111EBL;
        return n ^ (n >>> 31);
    }
}
