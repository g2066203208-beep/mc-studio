package dev.realwalkers.aquaticdrums;

/** Bounded sampled response. No world state, clients, sounds or damage. */
final class DrumImpact {
    static final int DURATION=10;
    record Sample(float angle,float axisX,float axisZ,float compression) {}
    private record R(double x,double z,double strength){}
    private final boolean cymbal;
    private final R r;
    private DrumImpact(boolean cymbal,R r){this.cymbal=cymbal;this.r=r;}
    static DrumImpact at(String piece,double x,double z,double radius) {
        boolean cymbal=piece.equals("hi_hat")||piece.equals("hat_bottom")||piece.equals("crash")||piece.equals("ride");
        double magnitude=Math.hypot(x,z);
        return new DrumImpact(cymbal,magnitude<1e-7||radius<=0?new R(0,0,0):
            new R(z/magnitude,-x/magnitude,Math.min(1,magnitude/radius)));
    }
    Sample sample(String key,int age) {
        if(age>=DURATION)return new Sample(0,1,0,0);
        double t=Math.max(0,age);
        if(cymbal) {
            float tilt=(float)(.125*r.strength*Math.exp(-.25*t)*Math.cos(1.15*t));
            return new Sample(tilt,(float)r.x,(float)r.z,0);
        }
        if(key.equals("kick_pedal"))
            return new Sample((float)(.115*Math.exp(-.48*t)*Math.cos(.65*t)),1,0,0);
        return new Sample(0,1,0,(float)(.032*Math.exp(-.42*t)*Math.cos(1.12*t)));
    }
}
