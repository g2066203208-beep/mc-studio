package dev.cloudwindow;

import static dev.cloudwindow.ShipPortalSpan.Side.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Shared simulation geometry for an upright two-world view. Only the boundary rotates. */
final class RotatingSeam {
    private static final double TAU=2*Math.PI, EPS=1e-8;
    record Vec(double x,double y,double z) {
        Vec {
            if(!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z))
                throw new IllegalArgumentException("non-finite seam vector");
        }
        Vec add(Vec b){return new Vec(x+b.x,y+b.y,z+b.z);}
        Vec sub(Vec b){return new Vec(x-b.x,y-b.y,z-b.z);}
        Vec mul(double a){return new Vec(a*x,a*y,a*z);}
        double dot(Vec b){return x*b.x+y*b.y+z*b.z;}
    }
    record Frame(Vec source,Vec target,Vec u,Vec v,Vec intoTarget,double width,double length) {
        double depth(Vec sourcePoint){return sourcePoint.sub(source).dot(intoTarget);}
        Vec toTarget(Vec sourcePoint){return target.add(sourcePoint.sub(source));}
        Vec toSource(Vec targetPoint){return source.add(targetPoint.sub(target));}
        Vec corner(double s,double t){return source.add(u.mul(s*width*.5)).add(v.mul(t*length*.5));}
        // A Ray/contact on the mathematical seam belongs to the source, never both.
        ShipPortalSpan.Side side(Vec point){return depth(point)>EPS?TARGET:SOURCE;}
        boolean withinAperture(Vec sourcePoint){
            var d=sourcePoint.sub(source);
            return Math.abs(d.dot(u))<=width*.5+EPS&&Math.abs(d.dot(v))<=length*.5+EPS;
        }
    }
    record Motion(Vec sourceAnchor,Vec targetAnchor,Vec tangentDrift,double periodTicks,double width,double length){
        Motion {
            if(!(periodTicks>=2&&Double.isFinite(periodTicks)&&width>0&&Double.isFinite(width)&&length>0&&Double.isFinite(length)))
                throw new IllegalArgumentException("invalid seam motion");
        }
        Frame at(long tick,double alpha){
            if(tick<0||!(alpha>=0&&alpha<=1))throw new IllegalArgumentException("invalid time step");
            // One absolute clock, sampled by server physics and at an interpolated client frame.
            double cycles=((tick%periodTicks)+alpha)/periodTicks;
            double sin=Math.sin(TAU*cycles),cos=Math.cos(TAU*cycles);
            var move=tangentDrift.mul(tick+alpha);
            return new Frame(sourceAnchor.add(move),targetAnchor.add(move),
                new Vec(cos,-sin,0),new Vec(0,0,1),new Vec(-sin,-cos,0),width,length);
        }
    }
    record Parts(UUID hull,List<Vec> sourceVertices,List<Vec> targetVertices,boolean touchesBoundary) {
        Parts {
            sourceVertices=List.copyOf(sourceVertices);targetVertices=List.copyOf(targetVertices);
        }
        boolean spans(){return !sourceVertices.isEmpty()&&!targetVertices.isEmpty();}
        boolean mayHandoff(){return !touchesBoundary&&sourceVertices.isEmpty()&&!targetVertices.isEmpty();}
    }
    /** Clips the eight corners of one original convex hull cell (indexed by axis bits).
     * Resulting exact plane intersections, not axis-aligned approximations, are shared by both pieces.
     * Target vertices are in the target dimension. Shared points are not independent collision owners.
     */
    static Parts split(UUID hull,List<Vec> corners,Frame frame){
        if(hull==null||corners.size()!=8)throw new IllegalArgumentException("need one identity and eight corners");
        double[] depth=new double[8];
        var near=new ArrayList<Vec>(12); var far=new ArrayList<Vec>(12);
        boolean sourceVolume=false,targetVolume=false,boundaryContact=false;
        for(int i=0;i<8;i++){
            var p=corners.get(i);double d=depth[i]=frame.depth(p);
            if(d<=EPS)near.add(p);
            if(d>=-EPS)far.add(frame.toTarget(p));
            boundaryContact|=Math.abs(d)<=EPS;
            sourceVolume|=d< -EPS;
            targetVolume|=d>EPS;
        }
        for(int i=0;i<8;i++)for(int axis=1;axis<=4;axis<<=1){
            int j=i^axis;
            if(i>=j)continue;
            double a=depth[i],b=depth[j];
            if((a< -EPS&&b>EPS)||(a>EPS&&b< -EPS)){
                var p=corners.get(i).add(corners.get(j).sub(corners.get(i)).mul(a/(a-b)));
                near.add(p);far.add(frame.toTarget(p));
            }
        }
        return new Parts(hull, sourceVolume||!targetVolume?near:List.of(),targetVolume?far:List.of(),boundaryContact||sourceVolume&&targetVolume);
    }
    private RotatingSeam(){}
}
