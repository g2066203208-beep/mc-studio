package dev.cloudwindow;

/** Explicit address rules for the wider high-altitude return window. Legacy gates stay 2×2. */
public final class HeavenReturnWindow {
    private static final int OFFSET=16_384;
    public static final int WIDE=4;
    private HeavenReturnWindow() {}
    public static int anchor(int y, boolean wide) { return wide ? -OFFSET-y : y; }
    public static boolean wideAnchor(int wireY) { return wireY<=-OFFSET+4096 && wireY>=-OFFSET-4096; }
    public static int height(int wireY, boolean wide) { return wide ? -OFFSET-wireY : wireY; }
    public static boolean contains(int start, int coord, int width) {
        return (long)coord-start>=0 && (long)coord-start<width;
    }
}
