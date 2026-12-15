package dev.realwalkers.cart;

/** Authoritative space conventions for cart collision and both handle stances. +Z is the moving nose. */
public final class HandcartGeometry {
    public static final double BODY_WIDTH=1.18, BODY_HEIGHT=.91, STANCE=1.34, MAX_STEP=.12, HOLD_RADIUS=2.4;
    public enum Mode {PULL(1),PUSH(-1); public final int stance; Mode(int stance){this.stance=stance;}}
    public record Plan(double wantX,double wantZ,double desiredYaw){}
    private HandcartGeometry(){}
    public static double handleSide(double cartX,double cartZ,double personX,double personZ,double cartYaw) {
        double a=Math.toRadians(cartYaw);return -(personX-cartX)*Math.sin(a)+(personZ-cartZ)*Math.cos(a);
    }
    public static Plan target(Mode mode,double humanX,double humanZ,float heading){
        double a=Math.toRadians(heading),s=mode.stance*STANCE;
        return new Plan(humanX+s*Math.sin(a),humanZ-s*Math.cos(a),heading);
    }
    public static double modeSpeed(double previous,boolean blocked,boolean wantsMove){
        if(blocked||!wantsMove)return 0;
        return Math.min(MAX_STEP,Math.max(0,previous)+.035);
    }
}
