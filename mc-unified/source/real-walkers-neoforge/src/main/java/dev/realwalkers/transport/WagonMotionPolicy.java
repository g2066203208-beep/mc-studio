package dev.realwalkers.transport;

/** Native horizontal motion in blocks per tick. No entity, animation, or mod dependency. */
public final class WagonMotionPolicy {
    public static final double HAND_CRUISE=.28,HAND_ACCEL=.012,HAND_BRAKE=.034;
    public static final double TEAM_CRUISE=.29,TEAM_ACCEL=.0075,TEAM_BRAKE=.0175;
    private WagonMotionPolicy(){}

    public static double step(double actual,double target,double acceleration,double brake){
        double from=Double.isFinite(actual)?Math.max(0,actual):0;
        double to=Double.isFinite(target)?Math.max(0,target):0;
        return Math.max(from-Math.max(0,brake),Math.min(to,from+Math.max(0,acceleration)));
    }
    public static double horseCruise(double configured,double leftAttribute,double rightAttribute){
        if(!Double.isFinite(configured)||!Double.isFinite(leftAttribute)||!Double.isFinite(rightAttribute)||
            configured<=0||leftAttribute<=0||rightAttribute<=0)return 0;
        var draft=Math.min(leftAttribute,rightAttribute)*43.17/20*.82;
        return Math.min(TEAM_CRUISE,Math.min(configured*2.8,draft));
    }
    /** Safe speed at 1-tick granularity based on the speed permitted at a future point. */
    public static double approachLimit(double terminal,double brake,double distance,double buffer) {
        if(distance==Double.POSITIVE_INFINITY)return Double.POSITIVE_INFINITY;
        if(!Double.isFinite(distance))return terminal;
        return Math.sqrt(terminal*terminal+2*brake*Math.max(0,distance-buffer));
    }
    public static double teamTarget(double cruise,double heading,double bend,double bendDistance,double gateDistance,double endDistance){
        double absolute=Math.abs(heading);
        double curve=Math.abs(bend);
        double v=cruise;
        if(absolute>13)v=Math.min(v,lerp(cruise,.095,(absolute-13)/38));
        if(curve>17)v=Math.min(v,approachLimit(lerp(cruise,.100,(curve-17)/55),TEAM_BRAKE,bendDistance,5.0));
        v=Math.min(v,approachLimit(.135,TEAM_BRAKE,gateDistance,10.0));
        v=Math.min(v,approachLimit(0,TEAM_BRAKE,endDistance,1.8));
        return Math.max(0,v);
    }
    public static double queueTarget(double cruise,double heading,double remaining) {
        if(remaining<=.90)return 0;
        return Math.max(0,Math.min(Math.min(cruise,lerp(.110,.069,(Math.abs(heading)-20)/38)),
            approachLimit(0,TEAM_BRAKE,remaining,.70)));
    }
    public static double handTarget(double heading,double gateDistance,double remaining) {
        var v=lerp(HAND_CRUISE,.095,(Math.abs(heading)-12)/53);
        v=Math.min(v,approachLimit(.125,HAND_BRAKE,gateDistance,8));
        return Math.min(v,approachLimit(0,HAND_BRAKE,remaining,.025));
    }
    private static double lerp(double a,double b,double fraction) {
        return a+(b-a)*Math.clamp(fraction,0,1);
    }
    /** Signed forward distance of a gate if the wagon's upcoming lane passes it. */
    public static double gateAlong(double x,double z,double ux,double uz) {
        double along=x*ux+z*uz;
        return along>=-3.5&&along<=25&&Math.abs(x*uz-z*ux)<=8?Math.max(0,along):Double.POSITIVE_INFINITY;
    }
}
