package dev.realwalkers.worldgen;

/** Profiles are evaluated in block coordinates, independent of chunk build order. */
final class ClaimTerrainBlend {
    static final int EDGE_BLEND=64;
    private ClaimTerrainBlend(){}
    static double weight(int gap,int reach){
        double x=1.0-Math.clamp(gap/(double)reach,0,1);
        return x*x*(3-2*x);
    }
    static int soften(int natural,int datum,int gap,int reach){
        return (int)Math.round(natural+(datum-natural)*weight(gap,reach));
    }
    static int garden(int natural,int datum,int gap){
        int cap=Math.min(12,(gap+1)/2);
        return Math.clamp(natural,datum-cap,datum+cap);
    }
    static int driveway(int floor,int naturalEnd,int run){
        return floor+Math.clamp(naturalEnd-floor,-10,10)*Math.max(0,Math.min(40,run-8))/40;
    }
    static int gap(int x,int low,int high){
        return Math.max(0,Math.max(low-x,x-high));
    }
}
