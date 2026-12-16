package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

final class CapitalPavedNetworkSmoke {
 public static void main(String... unused){
  var c=new Cell(0,0);var west=new Cell(-1,0);var east=new Cell(1,0);var end=new Cell(2,0);var alley=new Cell(1,1);
  var roads=new TreeMap<Cell,Road>();
  roads.put(c,new Road(c,64,EnumSet.of(Side.EAST,Side.WEST),true,9));
  roads.put(west,new Road(west,64,EnumSet.of(Side.EAST),true,9));
  roads.put(east,new Road(east,64,EnumSet.of(Side.EAST,Side.WEST,Side.SOUTH),false,9));
  roads.put(end,new Road(end,64,EnumSet.of(Side.WEST),false,9));
  roads.put(alley,new Road(alley,64,EnumSet.of(Side.NORTH),false,5));
  var plan=new Plan(Status.READY,roads,Map.of(),Set.of(),Map.of("east",List.of(c,east,end)),5,0,0);
  var a=new CapitalPavedNetwork.Access(new CapitalPavedNetwork.P(32,23),Side.WEST);
  var p=CapitalPavedNetwork.make(plan,c,List.of(a),Set.of(west));
  for(int x=-8;x<=40;x++) assert p.ground().get(new CapitalPavedNetwork.P(x,8))==CapitalPavedNetwork.Surface.BRICK;
  assert p.ground().get(new CapitalPavedNetwork.P(24,22))==CapitalPavedNetwork.Surface.SETTS;
  assert p.ground().get(new CapitalPavedNetwork.P(31,23))==CapitalPavedNetwork.Surface.SETTS;
  assert p.ground().keySet().stream().allMatch(x->roads.containsKey(x.chunk()));
  var origin=new CapitalPavedNetwork.P(8,8);var seen=new HashSet<CapitalPavedNetwork.P>();var next=new ArrayDeque<CapitalPavedNetwork.P>();
  seen.add(origin);next.add(origin);
  while(!next.isEmpty()){var n=next.removeFirst();for(var s:Side.values()){
      var x=n.step(s);if(p.ground().containsKey(x)&&seen.add(x))next.add(x);
  }}
  assert seen.size()==p.ground().size();
  System.out.println("CapitalPavedNetworkSmoke PASS grade-level brick spine, entrance and carriageway seams, parcel bounds and global paving connectivity.");
 }
}
