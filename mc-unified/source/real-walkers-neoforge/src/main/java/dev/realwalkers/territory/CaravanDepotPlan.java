package dev.realwalkers.territory;
import java.util.*;
/** Reusable depot: separate ingress/egress, a parking apron, a dry cargo counter, no created stock. */
public final class CaravanDepotPlan {
 private CaravanDepotPlan(){}
 public record Point(int x,int z){}
 public record Plan(Point inbound,Point outbound,Point berth,Point barrel,Set<Point> paving,Set<Point> clearance){
  public Plan{paving=Set.copyOf(paving);clearance=Set.copyOf(clearance);}
 }
 public enum Facing{NORTH,EAST,SOUTH,WEST}
 @FunctionalInterface public interface Clear {boolean free(int x,int z);}
 public static Optional<Plan> find(Point origin,Facing roadSide,int width,int length,int standoff,Clear surveyed){
  if(width<19||width>32||length<9||length>18||standoff<4||standoff>16)throw new IllegalArgumentException("depot dimensions");
  // Width and depth start in depot-local coordinates. z=length+standoff is the road seam.
  var approachX=3;var egressX=width-4;
  var inbound=place(origin,roadSide,approachX,length+standoff);
  var outbound=place(origin,roadSide,egressX,length+standoff);
  var berth=place(origin,roadSide,width/2,length/2);
  var barrel=place(origin,roadSide,width/2,0);
  var surface=new LinkedHashSet<Point>();var clear=new LinkedHashSet<Point>();
  for(int z=0;z<length;z++)for(int x=0;x<width;x++){
   var p=place(origin,roadSide,x,z);if(!surveyed.free(p.x,p.z))return Optional.empty();
   surface.add(p);if(z>=1)clear.add(p);
  }
  for(int z=length;z<length+standoff;z++)for(int x:new int[]{approachX,egressX})for(int k=-2;k<=2;k++){
   var p=place(origin,roadSide,x+k,z);if(!surveyed.free(p.x,p.z))return Optional.empty();
   surface.add(p);clear.add(p);
  }
  if(clear.contains(barrel)||!clear.contains(berth)||inbound.equals(outbound))return Optional.empty();
  return Optional.of(new Plan(inbound,outbound,berth,barrel,surface,clear));
 }
 private static Point place(Point o,Facing f,int x,int z){
  return switch(f){
   case SOUTH->new Point(o.x+x,o.z+z);case WEST->new Point(o.x-z,o.z+x);
   case NORTH->new Point(o.x-x,o.z-z);case EAST->new Point(o.x+z,o.z-x);
  };
 }
}
