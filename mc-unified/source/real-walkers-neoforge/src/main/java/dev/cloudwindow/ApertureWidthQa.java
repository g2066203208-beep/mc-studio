package dev.cloudwindow;

/** Shared diagnostic aperture dimensions. Normal builds and portal packets are untouched. */
public final class ApertureWidthQa {
    static final int SIDE=Boolean.getBoolean("nativecloud.widePreviewQa")?Math.max(9,Math.min(40,Integer.getInteger("nativecloud.previewWidthQa",9))):1;
    static final double HALF=SIDE*.5;
    static double viewDistanceSquared(double dx,double dy,double dz) {
        // The 40-block disk test must cover the 40-block square footprint.
        // Retain the old center-distance policy for an ordinary one-block opening.
        if(SIDE<=1)return dx*dx+dy*dy+dz*dz;
        double shortX=Math.max(0,Math.abs(dx)-HALF);
        double shortZ=Math.max(0,Math.abs(dz)-HALF);
        return shortX*shortX+dy*dy+shortZ*shortZ;
    }
    private ApertureWidthQa(){}
}
