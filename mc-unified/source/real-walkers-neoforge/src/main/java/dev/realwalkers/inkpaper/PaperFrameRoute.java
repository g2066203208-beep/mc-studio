package dev.realwalkers.inkpaper;

import dev.cloudwindow.WindowGeometry;
import dev.cloudwindow.WindowGeometry.V;
import dev.cloudwindow.WindowGeometry.Opening;

import java.util.Objects;
import java.util.UUID;

/** Plan a link using the cloud gate's own geometry. This never invokes dimension travel. */
final class PaperFrameRoute {
    record Plan(V position,V velocity,V look){}
    enum Edge { NONE, FRONT, WALL_LEFT, WALL_RIGHT }
    record Frame(UUID id,Opening mouth,Opening exit){
        Frame{
            Objects.requireNonNull(id);
            requireWall(mouth);
            requireWall(exit);
            if(Math.abs(mouth.width()-exit.width())>1e-8||Math.abs(mouth.height()-exit.height())>1e-8)
                throw new IllegalArgumentException("mismatched frames");
        }
        Frame reverse(){return new Frame(id,exit,mouth);}
    }
    private static void requireWall(Opening a){
        Objects.requireNonNull(a);
        if(Math.abs(a.face().n.y())>.01||a.width()<1||a.height()<2||a.width()>6||a.height()>8)
            throw new IllegalArgumentException("requires a vertical usable frame");
    }
    static Edge entry(Frame frame,V oldCenter,V nextCenter,boolean paper,double halfWidth,double halfHeight){
        if(!(halfWidth>=0&&halfHeight>=0&&halfWidth<1.5&&halfHeight<1.5))return Edge.NONE;
        var a=frame.mouth();
        double u0=oldCenter.sub(a.origin()).dot(a.face().u()),u1=nextCenter.sub(a.origin()).dot(a.face().u());
        double v0=oldCenter.sub(a.origin()).dot(a.face().v()),v1=nextCenter.sub(a.origin()).dot(a.face().v());
        double w=a.width()/2,h=a.height()/2-halfHeight;
        if(w<=halfWidth||h<0)return Edge.NONE;
        if(!paper){
            if(!a.crossed(oldCenter,nextCenter))return Edge.NONE;
            double t=a.depth(oldCenter)/(a.depth(oldCenter)-a.depth(nextCenter));
            return Math.abs(u0+(u1-u0)*t)+halfWidth<=w&&Math.abs(v0+(v1-v0)*t)<=h?Edge.FRONT:Edge.NONE;
        }
        if(Math.abs(a.depth(oldCenter))>.18||Math.abs(a.depth(nextCenter))>.18||Math.abs(u1-u0)>.7)return Edge.NONE;
        double left=-w+halfWidth,right=w-halfWidth;
        Edge e=u0<left&&u1>=left&&u1<=right?Edge.WALL_LEFT:
            u0>right&&u1<=right&&u1>=left?Edge.WALL_RIGHT:Edge.NONE;
        if(e==Edge.NONE)return e;
        double t=((e==Edge.WALL_LEFT?left:right)-u0)/(u1-u0);
        return Math.abs(v0+(v1-v0)*t)<=h&&Math.abs(v1)<=h?e:Edge.NONE;
    }
    static Plan plan(Frame f,V center,V velocity,V view){
        return new Plan(WindowGeometry.transfer(center,f.mouth(),f.exit()),
            WindowGeometry.transferVector(velocity,f.mouth(),f.exit()),WindowGeometry.transferVector(view,f.mouth(),f.exit()));
    }
    private PaperFrameRoute(){}
}
