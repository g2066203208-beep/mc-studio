package dev.realwalkers.city;

/** Shared centerline for the native singleplayer flat-world trade-road template. */
public final class FlatTradeRoadGeometry {
    private FlatTradeRoadGeometry(){}
    public static int centerX(int z){return z>=-153&&z<=-65?1:0;}
}
