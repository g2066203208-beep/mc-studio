package dev.cloudwindow;

/** Shared diagnostic aperture dimensions. Normal builds and portal packets are untouched. */
public final class ApertureWidthQa {
    static final int SIDE=Boolean.getBoolean("nativecloud.widePreviewQa")?Math.max(9,Math.min(40,Integer.getInteger("nativecloud.previewWidthQa",9))):1;
    static final double HALF=SIDE*.5;
    private ApertureWidthQa(){}
}
