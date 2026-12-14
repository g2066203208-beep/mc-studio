package dev.realwalkers;

public final class RoadTravelerSocialCheck {
    public static void main(String[] args) {
        check(0,2,0,0,0,4,0);
        check(6.25,2,2.5,0,0,4,0);
        check(4,6,0,0,0,4,0);
        check(0,2,2,0,0,4,4);
        check(25,3,4,0,0,0,0);
        System.out.println("Road social lane: sparse straight/diagonal segments, endpoint and degenerate line pass.");
    }
    private static void check(double expect,double x,double z,double ax,double az,double bx,double bz) {
        double actual=RoadTravelerSocial.segmentDistanceSq(x,z,ax,az,bx,bz);
        if(Math.abs(actual-expect)>1e-7)throw new AssertionError(actual+" != "+expect);
    }
}
