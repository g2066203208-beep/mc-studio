package dev.cloudwindow;
import java.util.List;
import static dev.cloudwindow.ShipPortalMesh.*;
import static dev.cloudwindow.ShipPortalSpan.*;
public final class ShipPortalMeshCheck {
 static void yes(boolean b){if(!b)throw new AssertionError();}
 static double area(List<Vertex> p){
   var n=new V(0,0,0);
   for(int i=0;i<p.size();i++)n=n.plus(p.get(i).position().cross(p.get((i+1)%p.size()).position()));
   return .5*Math.sqrt(n.x()*n.x()+n.y()*n.y()+n.z()*n.z());
 }
 public static void main(String[]args){
  var d=new V(100,192,-34);
  for(var axis:Axis.values())for(int dir:new int[]{-1,1}){
   V east=switch(axis){case X->new V(0,1,0);case Y,Z->new V(1,0,0);};
   V a=axis.with(east, -2), b=axis.with(east,2), c=axis.with(new V(0,0,0),2), f=axis.with(new V(0,0,0),-2);
   var whole=List.of(new Vertex(a,0,0),new Vertex(b,1,0),new Vertex(c,1,1),new Vertex(f,0,1));
   var gate=new Aperture(axis,0,dir,d);
   var clipped=split(whole,gate);
   yes(clipped.source().size()==4&&clipped.target().size()==4);
   yes(Math.abs(area(clipped.source())+area(clipped.target())-area(whole))<1e-8);
   for(var source:clipped.source())if(axis.value(source.position())==0){
    yes(source.u()==.5);
    yes(clipped.target().stream().anyMatch(other->other.equals(source.translate(d))));
   }
   var flat=whole.stream().map(v->new Vertex(axis.with(v.position(),0),v.u(),v.v())).toList();
   yes(split(flat,gate).target().isEmpty());
  }
  System.out.println("ShipPortalMeshCheck: matching texture coordinates and winding at the seam; no duplicated coplanar face.");
 }
}
