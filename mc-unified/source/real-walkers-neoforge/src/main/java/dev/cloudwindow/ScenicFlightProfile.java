package dev.cloudwindow;

/** QA flight timing only: requested Sable velocity, never a pose or player teleport. */
final class ScenicFlightProfile {
    static final double CLEARANCE=28.0, CRUISE=2.4, CROSSING=1.8, MAX_STEP=.08;
    static final int HOLD_TICKS=160;
    // Measured from real Sable hover: zero world displacement required +0.7896 requested velocity.
    static final double GRAVITY_BIAS=.80;
    static double gravityCompensated(double requested){return requested+GRAVITY_BIAS;}
    enum Phase { APPROACH, DEPART, HOLD }
    private Phase phase=Phase.APPROACH;
    private int holdTicks;
    private double request;
    Phase phase(){return phase;}
    int holdTicks(){return holdTicks;}
    void startApproach(){phase=Phase.APPROACH;holdTicks=0;request=0;}
    void afterCrossing(int forward,double actualVy){
        phase=Phase.DEPART;holdTicks=0;request=Math.clamp(actualVy,-CRUISE,CRUISE);
    }
    static double clearance(double plane,int forward,double low,double high){
        if(forward!=1&&forward!=-1||!Double.isFinite(plane)||!Double.isFinite(low)||!Double.isFinite(high)||low>high)
            throw new IllegalArgumentException("invalid flight clearance");
        return forward>0?plane-high:low-plane;
    }
    double tick(int forward,double clearance,double actualVy,boolean ready){
        if(forward!=1&&forward!=-1||!Double.isFinite(clearance)||!Double.isFinite(actualVy))throw new IllegalArgumentException("invalid flight sample");
        double desired;
        if(phase==Phase.APPROACH){
            // Approach slowly at the seam; if the target is not ready, brake before the seam.
            desired=forward*(ready?(clearance>12?CRUISE:CROSSING):0);
        }else{
            // Use the closest point of the complete hull, not the rider or ship center.
            double error=CLEARANCE-clearance;
            desired=-forward*Math.clamp(error*.35,-CRUISE,CRUISE);
            if(Math.abs(error)<=1.5&&Math.abs(actualVy)<=.55){
                phase=Phase.HOLD;holdTicks++;
            }else{phase=Phase.DEPART;holdTicks=0;}
            if(holdTicks>=HOLD_TICKS&&ready){
                phase=Phase.APPROACH;
                desired=forward*CRUISE;
            }
        }
        request+=Math.clamp(desired-request,-MAX_STEP,MAX_STEP);
        return request;
    }
}
