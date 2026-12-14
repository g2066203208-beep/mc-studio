package dev.realwalkers.transport;

import java.util.ArrayDeque;

/** Horizontal trail distance, not an offset from a potentially abruptly rotating NPC. */
public final class HandcartTrail {
    public record Sample(double x,double y,double z) {
        public double span(Sample b){return Math.hypot(b.x-x,b.z-z);}
        Sample lerp(Sample b,double f){return new Sample(x+(b.x-x)*f,y+(b.y-y)*f,z+(b.z-z)*f);}
    }
    private final ArrayDeque<Sample> back=new ArrayDeque<>();
    public void clear(){back.clear();}
    public void push(Sample p){
        Sample old=back.peekFirst();
        if(old!=null && old.span(p)<.025) return;
        back.addFirst(p);
        if(back.size()>90)back.removeLast();
    }
    public Sample behind(double distance) {
        if (!Double.isFinite(distance) || distance<0) return null;
        Sample prev=null;
        for(Sample p:back){
            if(prev!=null){
                double d=prev.span(p);
                if(d>=distance) return prev.lerp(p,distance/d);
                distance-=d;
            }
            prev=p;
        }
        return prev;
    }
}
