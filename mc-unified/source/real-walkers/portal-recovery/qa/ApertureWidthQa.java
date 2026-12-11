package dev.cloudwindow;

/** Shared diagnostic aperture dimensions. Normal builds and portal packets are untouched. */
public final class ApertureWidthQa {
    static final int SIDE=Boolean.getBoolean("nativecloud.widePreviewQa")?9:1;
    static final double HALF=SIDE*.5;
    private ApertureWidthQa(){}
}
