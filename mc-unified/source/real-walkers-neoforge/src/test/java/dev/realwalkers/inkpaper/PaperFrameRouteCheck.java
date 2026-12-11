package dev.realwalkers.inkpaper;

import dev.cloudwindow.WindowGeometry.*;
import java.util.UUID;

public final class PaperFrameRouteCheck {
    static void is(PaperFrameRoute.Edge a,PaperFrameRoute.Edge b){if(a!=b)throw new AssertionError(a+" != "+b);}
    public static void main(String[] args){
        var a=new Opening(new V(12,70,8),Face.SOUTH,2,2.5);
        var b=new Opening(new V(16,-57,21),Face.EAST,2,2.5);
        var f=new PaperFrameRoute.Frame(UUID.randomUUID(),a,b);
        var l=PaperFrameRoute.Edge.WALL_LEFT;var r=PaperFrameRoute.Edge.WALL_RIGHT;var n=PaperFrameRoute.Edge.NONE;
        is(l,PaperFrameRoute.entry(f,a.from(-1.1,0,.03),a.from(-.7,0,.03),true,.2,.9));
        is(r,PaperFrameRoute.entry(f,a.from(1.1,0,.03),a.from(.7,0,.03),true,.2,.9));
        is(n,PaperFrameRoute.entry(f,a.from(-1.1,.5,.03),a.from(-.7,.5,.03),true,.2,.9));
        is(n,PaperFrameRoute.entry(f,a.from(-1.1,0,.5),a.from(-.7,0,.5),true,.2,.9));
        is(n,PaperFrameRoute.entry(f,a.from(-.7,0,.03),a.from(-.6,0,.03),true,.2,.9));
        is(PaperFrameRoute.Edge.FRONT,PaperFrameRoute.entry(f,a.from(0,0,.15),a.from(0,0,-.15),false,.2,.9));
        var q=a.from(.1,.1,-.05);var v=new V(.1,-.2,.31);var look=new V(0,0,1);
        var p=PaperFrameRoute.plan(f,q,v,look);var back=PaperFrameRoute.plan(f.reverse(),p.position(),p.velocity(),p.look());
        for(var x:new V[]{back.position().sub(q),back.velocity().sub(v),back.look().sub(look)})
            if(x.dot(x)>1e-18)throw new AssertionError("paired frame changed state");
        System.out.println("PaperFrameRouteCheck: both wall-entry edges, normal entry, frame fit, vector and pose round-trip.");
    }
}
