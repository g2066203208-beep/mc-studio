package dev.cloudwindow;

import java.util.ArrayList;
import java.util.List;
import static dev.cloudwindow.ShipPortalSpan.*;

/** Reference clipping for textured ship polygons across parallel openings; no renderer or shader side effects. */
final class ShipPortalMesh {
    record Vertex(V position,double u,double v){
        Vertex{if(position==null||!Double.isFinite(u)||!Double.isFinite(v))throw new IllegalArgumentException();}
        Vertex translate(V offset){return new Vertex(position.plus(offset),u,v);}
    }
    record MeshSplit(List<Vertex> source,List<Vertex> target){
        MeshSplit{source=List.copyOf(source);target=List.copyOf(target);}
    }
    static MeshSplit split(List<Vertex> polygon,Aperture gate){
        if(polygon.size()<3||polygon.size()>32)throw new IllegalArgumentException("unsupported polygon size");
        boolean neg=false,pos=false;
        for(var v:polygon){double d=gate.depth(v.position);neg|=d<0;pos|=d>0;}
        if(!pos)return new MeshSplit(polygon,List.of()); // exactly-on-seam geometry is emitted once
        if(!neg)return new MeshSplit(List.of(),polygon.stream().map(v->v.translate(gate.targetOffset())).toList());
        return new MeshSplit(clip(polygon,gate,false),clip(polygon,gate,true).stream().map(v->v.translate(gate.targetOffset())).toList());
    }
    private static List<Vertex> clip(List<Vertex> p,Aperture gate,boolean far){
        var out=new ArrayList<Vertex>();
        var a=p.getLast();
        for(var b:p){
            double da=gate.depth(a.position),db=gate.depth(b.position);
            // Keep seam points in both clipped polygons as boundary vertices, not as separate surfaces.
            if(da<0&&db>0||da>0&&db<0){
                double t=da/(da-db);
                var x=a.position;var y=b.position;
                var q=new V(mix(x.x(),y.x(),t),mix(x.y(),y.y(),t),mix(x.z(),y.z(),t));
                q=gate.axis().with(q,gate.sourcePlane()); // exact seam, not two near-coincident edges
                out.add(new Vertex(q,mix(a.u,b.u,t),mix(a.v,b.v,t)));
            }
            if(far?db>=0:db<=0)out.add(b);
            a=b;
        }
        return out.size()<3?List.of():out;
    }
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
    private ShipPortalMesh(){}
}
