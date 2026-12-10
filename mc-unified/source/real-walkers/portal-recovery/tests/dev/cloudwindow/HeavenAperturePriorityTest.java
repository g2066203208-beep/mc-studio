package dev.cloudwindow;

public final class HeavenAperturePriorityTest {
    public static void main(String[] args){
        double p=127.125;
        need(HeavenAperturePriority.near(.5,p,.5,.5,125.505,.5)); // the standing eye crosses here
        need(HeavenAperturePriority.near(.5,p,.5,.5,124.5,.5)); // fast physical approach may overshoot
        need(!HeavenAperturePriority.near(.5,p,.5,.5,123,.5)); // don't strand a player if gate is unready
        need(!HeavenAperturePriority.near(.5,p,.5,1.02,125.4,.5));
        need(!HeavenAperturePriority.near(.5,p,.5,.5,133,.5));
        System.out.println("Heaven aperture priority: footprint and bounded descent grace verified.");
    }
    private static void need(boolean pass){if(!pass)throw new AssertionError("portal priority");}
}
