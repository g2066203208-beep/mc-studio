package dev.cloudwindow;

/** Monotonic budgets for a real, render-confirmed portal arrival, not a screen timer. */
final class RenderHandoffLease {
    static final long STARTUP_CAP_NS = 8_000_000_000L;
    static final long DRAW_CAP_NS = 1_100_000_000L;
    private final long armedAt;
    private long firstArrivalFrame;
    private boolean started;
    private boolean destinationSubmittedThisFrame;

    RenderHandoffLease(long now){armedAt=now;}
    void beginFrame(){destinationSubmittedThisFrame=false;}
    void arrivedFrame(long now){
        if(!started){firstArrivalFrame=now;started=true;}
    }
    void submittedDestinationLayers(int actualSubmissions){
        if(started&&actualSubmissions>0)destinationSubmittedThisFrame=true;
    }
    boolean hasDestinationFrame(){return destinationSubmittedThisFrame;}
    boolean expired(long now){
        return started?now-firstArrivalFrame>=DRAW_CAP_NS:now-armedAt>=STARTUP_CAP_NS;
    }
}
