package dev.cloudwindow;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Two world-space pieces of one authoritative hull, for parallel translated portals.
 * Geometry only: the caller must adapt its collision solver and scene renderer to these pieces.
 */
final class ShipPortalSpan {
    enum Side { SOURCE, TARGET }
    enum Axis {
        X,Y,Z;
        double value(V v){return switch(this){case X->v.x;case Y->v.y;case Z->v.z;};}
        V with(V v,double c){return switch(this){case X->new V(c,v.y,v.z);case Y->new V(v.x,c,v.z);case Z->new V(v.x,v.y,c);};}
    }
    record V(double x,double y,double z){
        V{if(!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z))throw new IllegalArgumentException("nonfinite vector");}
        V plus(V o){return new V(x+o.x,y+o.y,z+o.z);}
        V minus(V o){return new V(x-o.x,y-o.y,z-o.z);}
        V cross(V o){return new V(y*o.z-z*o.y,z*o.x-x*o.z,x*o.y-y*o.x);}
    }
    record Box(V min,V max){
        Box{if(!(min.x<max.x&&min.y<max.y&&min.z<max.z))throw new IllegalArgumentException("empty hull part");}
        Box shifted(V move){return new Box(min.plus(move),max.plus(move));}
        double volume(){return (max.x-min.x)*(max.y-min.y)*(max.z-min.z);}
    }
    record Aperture(Axis axis,double sourcePlane,int forward,V targetOffset){
        Aperture{
            if(axis==null||!Double.isFinite(sourcePlane)||!Double.isFinite(sourcePlane+axis.value(targetOffset))||
                (forward!=1&&forward!=-1))throw new IllegalArgumentException("invalid parallel plane");
        }
        double targetPlane(){return sourcePlane+axis.value(targetOffset);}
        double depth(V p){return forward*(axis.value(p)-sourcePlane);}
    }
    static Aperture reverse(Aperture gate){
        return new Aperture(gate.axis(),gate.targetPlane(),-gate.forward(),new V(0,0,0).minus(gate.targetOffset()));
    }
    record Piece(UUID owner,int hullPart,Side side,Box bounds){}
    record Span(UUID owner,List<Piece> source,List<Piece> target){
        Span{source=List.copyOf(source);target=List.copyOf(target);}
        boolean straddles(){return !source.isEmpty()&&!target.isEmpty();}
        /** Ownership may move only after the last actual piece completely clears the seam. */
        boolean mayHandOff(){return source.isEmpty()&&!target.isEmpty();}
    }
    record BodyImpulse(V force,V moment){}
    static Span split(UUID owner,List<Box> hullInSourceSpace,Aperture gate){
        if(owner==null||hullInSourceSpace.isEmpty())throw new IllegalArgumentException("missing hull identity");
        var source=new ArrayList<Piece>();var target=new ArrayList<Piece>();
        for(int i=0;i<hullInSourceSpace.size();i++){
            var part=hullInSourceSpace.get(i);
            var near=clip(part,gate,Side.SOURCE);
            var far=clip(part,gate,Side.TARGET);
            if(near!=null)source.add(new Piece(owner,i,Side.SOURCE,near));
            if(far!=null)target.add(new Piece(owner,i,Side.TARGET,far.shifted(gate.targetOffset)));
        }
        return new Span(owner,source,target);
    }
    private static Box clip(Box b,Aperture gate,Side world){
        Axis axis=gate.axis;double a=axis.value(b.min),z=axis.value(b.max);
        boolean lower=world==Side.SOURCE?gate.forward>0:gate.forward<0;
        double min=lower?a:Math.max(a,gate.sourcePlane);
        double max=lower?Math.min(z,gate.sourcePlane):z;
        return min<max?new Box(axis.with(b.min,min),axis.with(b.max,max)):null;
    }
    static Side ownerOfContact(V sourceSpacePoint,Aperture gate){
        return gate.depth(sourceSpacePoint)<=0?Side.SOURCE:Side.TARGET;
    }
    /** Maps a side's contact to the same body origin; exact seam contacts belong to source only. */
    static BodyImpulse mappedContact(Side from,V worldHit,V impulse,V centerInSourceSpace,Aperture gate){
        var p=from==Side.TARGET?worldHit.minus(gate.targetOffset):worldHit;
        if(from!=ownerOfContact(p,gate))return null;
        return new BodyImpulse(impulse,p.minus(centerInSourceSpace).cross(impulse));
    }
    private ShipPortalSpan(){}
}
