package dev.realwalkers;
public final class WingIdleTest {
    public static void main(String[] args) {
        float w=WingIdle.weight(true,0,0);
        if (w!=1 || WingIdle.weight(false,0,0)!=0 || WingIdle.weight(true,1,0)!=0 ||
                WingIdle.weight(true,0,1)!=0) throw new AssertionError("idle blend gates");
        if (WingIdle.sweep(1,w,0,true)!=-WingIdle.sweep(1,w,1,true)) throw new AssertionError("mirroring");
        if (Math.abs(WingIdle.sweep(1,w,0,true)-WingIdle.sweep(1,w,0,false))<.015f) throw new AssertionError("feather lag");
        if (Math.abs(WingIdle.sweep(1,w,0,true)-WingIdle.sweep(5,w,0,true))<.1f) throw new AssertionError("idle frozen");
        System.out.println("Stationary wing motion, falloff, mirror and feather lag passed");
    }
}
