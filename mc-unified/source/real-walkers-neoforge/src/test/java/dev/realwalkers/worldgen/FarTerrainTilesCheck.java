package dev.realwalkers.worldgen;

public final class FarTerrainTilesCheck {
    public static void main(String[] args) {
        int x = -67, z = -2, near = 6, far = 64;
        var tiles = FarTerrainTiles.plan(x, z, near, far);
        int[][] filled = new int[2 * far + 1][2 * far + 1];
        int[] sizes = new int[9];
        var builder = new FarTerrainTiles.Builder((a, b) -> {
            double floor = Math.sin(a * 0.04) * 33 + Math.cos(b * 0.03) * 38 + 64;
            return new FarTerrainTiles.Height(Math.max(63, floor), floor);
        });
        for (var tile : tiles) {
            sizes[tile.width()]++;
            builder.build(tile);
            for (int i = 0; i < tile.width(); i++)
                for (int j = 0; j < tile.width(); j++)
                    filled[far + tile.chunkX() + i - x][far + tile.chunkZ() + j - z]++;
        }
        for (int a = -far; a <= far; a++)
            for (int b = -far; b <= far; b++)
                check(filled[far+a][far+b] == (Math.max(Math.abs(a), Math.abs(b)) > near ? 1 : 0),
                    "near exclusion + exact far cover at " + a + "," + b);
        for (int width : new int[]{1,2,4,8}) check(sizes[width] > 0, "missing tile width " + width);
        for (int width : new int[]{1,2,4}) {
            var coarse = builder.build(new FarTerrainTiles.Tile(-8, -8, width * 2));
            for (int part = 0; part < 2; part++) {
                var fine = builder.build(new FarTerrainTiles.Tile(-8 + width * 2, -8 + part * width, width));
                for (int j = 0; j <= FarTerrainTiles.CELLS; j++) {
                    int fineStep = width * 2, zFine = j * fineStep;
                    if (zFine % 16 != 0 && j % 2 != 0) continue;
                    int slot = j / 2 + part * FarTerrainTiles.CELLS / 2;
                    check(coarse[FarTerrainTiles.CELLS][slot].equals(fine[0][j]), "mixed tile edge");
                }
            }
        }
        int covered = filled.length * filled.length - (2 * near + 1) * (2 * near + 1);
        int samples = builder.queryCount();
        for (var t : tiles) builder.build(t);
        check(builder.queryCount() == samples, "samples must be reused");
        check(tiles.size() < covered / 8, "insufficient aggregation");
        System.out.printf("%d covered chunk columns; %d tiles (1:%d 2:%d 4:%d 8:%d), %d unique surface samples; exact coverage and seams pass%n",
            covered, tiles.size(), sizes[1], sizes[2], sizes[4], sizes[8], samples);
    }
    private static void check(boolean good, String why) { if (!good) throw new AssertionError(why); }
}
