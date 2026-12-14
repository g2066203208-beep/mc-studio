package dev.realwalkers.transport;
import dev.realwalkers.transport.HandcartTrail.Sample;
public final class HandcartTrailCheck {
    public static void main(String[] args){
        var t=new HandcartTrail();
        if(t.behind(1)!=null)throw new AssertionError("empty");
        t.push(new Sample(0,100,0));t.push(new Sample(1,100,0));t.push(new Sample(1,100.5,1));
        assertNear(t.behind(1.5),.5,100,0);
        assertNear(t.behind(.5),1,100.25,.5);
        assertNear(t.behind(9),0,100,0);
        t.clear();
        if(t.behind(-1)!=null||t.behind(1)!=null||t.behind(Double.NaN)!=null)throw new AssertionError("clear/invalid");
        System.out.println("Handcart trail: empty, bounded, curved, sloped, clear, invalid checks passed.");
    }
    static void assertNear(Sample p,double x,double y,double z){
        if(p==null||Math.abs(p.x()-x)>1e-8||Math.abs(p.y()-y)>1e-8||Math.abs(p.z()-z)>1e-8)
            throw new AssertionError(p);
    }
}
