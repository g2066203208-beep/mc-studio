package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.CapitalCarriageRoutes.*;
public final class CapitalCarriageCornersSmoke{
 public static void main(String[] args){
  var path=new ArrayList<Point>();
  for(int x=-10;x<=0;x++)path.add(new Point(x,0));
  for(int z=1;z<=10;z++)path.add(new Point(0,z));
  var good=CapitalCarriageCorners.round(path,2,5,(x,z)->1);
  if(!good.unrounded().isEmpty()||good.points().contains(new Point(0,0))||
     !good.points().getFirst().equals(path.getFirst())||!good.points().getLast().equals(path.getLast()))throw new AssertionError(good);
  for(int i=1;i<good.points().size();i++){
   var a=good.points().get(i-1);var b=good.points().get(i);
   if(Math.abs(a.x()-b.x())>1||Math.abs(a.z()-b.z())>1)throw new AssertionError("disjoint curve");
  }
  var blocked=CapitalCarriageCorners.round(path,2,5,(x,z)->x==-1&&z==1?0:1);
  if(!blocked.unrounded().equals(List.of(new Point(0,0)))||!blocked.points().equals(path))throw new AssertionError(blocked);
  System.out.println("rounded carriage turn, preserved endpoints, and occupied corner fail-closed PASS");
 }
}
