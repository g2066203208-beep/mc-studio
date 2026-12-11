package dev.cloudwindow;

/** Monotonic budgets for a real, render-confirmed portal arrival, not a screen timer. */
final class RenderHandoffLease {
    static final long STARTUP_CAP_NS = 8_000_000_000L;
    static final long DRAW_CAP_NS = 1_100_000_000L;
    private final long armedAt;
    private final long drawCap;
    private long firstArrivalFrame;
    private boolean started;
    private boolean destinationSubmittedThisFrame;

    RenderHandoffLease(long now){this(now,DRAW_CAP_NS);}
    RenderHandoffLease(long now,long drawCap){armedAt=now;this.drawCap=drawCap;}
    void beginFrame(){destinationSubmittedThisFrame=false;}
    void arrivedFrame(long now){
        if(!started){firstArrivalFrame=now;started=true;}
    }
    void submittedDestinationLayers(int actualSubmissions){
        if(started&&actualSubmissions>0)destinationSubmittedThisFrame=true;
    }
    boolean hasDestinationFrame(){return destinationSubmittedThisFrame;}
    /**
     * Wide scenes mesh their visible terrain at surface height, not at the incoming
     * player's height. The caller has already matched the authoritative client level
     * and horizontal chunk window. Permit a normal camera near that real player.
     */
    static boolean cameraWithinVerticalWindow(int width,int terrainY,double actualEyeY,double cameraY){
        if(!Double.isFinite(cameraY)||!Double.isFinite(actualEyeY))return false;
        if(width<=2)return Math.abs(cameraY-terrainY)<=8;
        return Math.abs(cameraY-terrainY)<=96 || Math.abs(cameraY-actualEyeY)<=12;
    }
    static boolean thirdPersonMayRender(int width,boolean attachedCamera,boolean loadedPlayerColumn,double tetherDistanceSquared){
        return width>=4&&attachedCamera&&loadedPlayerColumn&&Double.isFinite(tetherDistanceSquared)
            &&tetherDistanceSquared>=0&&tetherDistanceSquared<=26.0*26.0;
    }
    static boolean sameSurveyCenter(int wideX,int wideZ,int wideWidth,int coreX,int coreZ,int coreWidth){
        // Scene pieces start at the minimum corner, not the central gate chunk.
        return wideWidth>coreWidth&&coreWidth>0&&2L*wideX+wideWidth==2L*coreX+coreWidth
            &&2L*wideZ+wideWidth==2L*coreZ+coreWidth;
    }
    static boolean outsideCore(int firstX,int firstZ,int width,int x,int z){
        return x<firstX||z<firstZ||x>=(long)firstX+width||z>=(long)firstZ+width;
    }
    boolean expired(long now){
        return started?now-firstArrivalFrame>=drawCap:now-armedAt>=STARTUP_CAP_NS;
    }
}
