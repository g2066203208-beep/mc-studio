package dev.cloudwindow;

/** Explicit address rules for the wider high-altitude return window. Legacy gates stay 2×2. */
public final class HeavenReturnWindow {
    private static final int OFFSET=16_384;
    public static final int WIDE=4;
    public static final int VIEWPORT=6;
    private static final int VIEWPORT_OFFSET=32_768;
    static final int SURVEY=10;
    private static final int SURVEY_OFFSET=65_536;
    public static int encodeHeight(int y,int width) {
        return width==SURVEY ? -SURVEY_OFFSET-y : width==VIEWPORT ? -VIEWPORT_OFFSET-y : anchor(y,width==WIDE);
    }
    public static int decodeWidth(int wireY) {
        return Math.abs((long)wireY+SURVEY_OFFSET)<=4096 ? SURVEY : Math.abs((long)wireY+VIEWPORT_OFFSET)<=4096 ? VIEWPORT : wideAnchor(wireY)?WIDE:2;
    }
    public static int decodeHeight(int wireY,int width) {
        return width==SURVEY ? -SURVEY_OFFSET-wireY : width==VIEWPORT ? -VIEWPORT_OFFSET-wireY : height(wireY,width==WIDE);
    }
    static boolean isPairedRoute(boolean fromHeaven,boolean fromOverworld,boolean toHeaven,boolean toOverworld) {
        return (fromHeaven&&!fromOverworld&&toOverworld&&!toHeaven)
            || (fromOverworld&&!fromHeaven&&toHeaven&&!toOverworld);
    }
    private HeavenReturnWindow() {}
    public static int anchor(int y, boolean wide) { return wide ? -OFFSET-y : y; }
    public static boolean wideAnchor(int wireY) { return wireY<=-OFFSET+4096 && wireY>=-OFFSET-4096; }
    public static int height(int wireY, boolean wide) { return wide ? -OFFSET-wireY : wireY; }
    public static boolean interior(int start,int coord,int width) {
        return width<4 ? contains(start,coord,width) : contains(start+1,coord,width-2);
    }
    public static boolean replace(long age, boolean inside, boolean center, boolean descent, boolean streamed, int refresh) {
        if(!inside)return age>=12; // Never adopt a window which misses the actual destination.
        if(streamed&&descent)return false; // Keep usable terrain through imminent crossing.
        if(!center&&!descent&&age>=18)return true;
        return age>=refresh&&!descent;
    }
    public static boolean contains(int start, int coord, int width) {
        return (long)coord-start>=0 && (long)coord-start<width;
    }
}
