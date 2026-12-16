package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

final class CapitalOrganicStreetsSmoke {
 public static void main(String[] unused){
  var hub=new Cell(0,0);var east=new Cell(10,0);var gates=List.of(new Gate("east",east));
  var land=new TreeMap<Cell,Survey>();
  for(int x=-10;x<=10;x++)for(int z=-9;z<=9;z++){
   var c=new Cell(x,z);
   var use=c.equals(hub)?Use.PLAZA:z==0&&x>=0?Use.OLD_STREET:Use.VACANT;
   if((x==-5&&z==-4)||(x==4&&z==-3))use=Use.PROTECTED;
   land.put(c,new Survey(c,use,64,EnumSet.allOf(Side.class)));
  }
  for(int i=0;i<20;i++){
   var old=plan(i,land.values(),hub,gates,land::containsKey);var main=new TreeSet<Cell>();
   old.gatePaths().values().forEach(main::addAll);
   var palace=CapitalOrganicStreets.selectPalace(land,hub,main);
   var a=plan(i,land.values(),hub,gates,land::containsKey,palace);
   assert a.status()==Status.READY:a.status();
   assert palace.grounds().size()==9;
   assert !a.roads().containsKey(new Cell(-5,-4));
   assert a.roads().size()<old.roads().size();
   assert a.roads().containsKey(palace.approach());
   assert palace.grounds().stream().noneMatch(a.roads()::containsKey);
   var reach=new HashSet<Cell>();var q=new ArrayDeque<Cell>();q.add(hub);reach.add(hub);
   while(!q.isEmpty()){var at=q.remove();for(var s:a.roads().get(at).joins())if(reach.add(at.move(s)))q.add(at.move(s));}
   assert reach.size()==a.roads().size():"dead road";
   var reversed=new ArrayList<>(land.values());Collections.reverse(reversed);
   assert a.equals(plan(i,reversed,hub,gates,land::containsKey,palace));
  }
  System.out.println("CapitalOrganicStreets smoke PASS: protected plots, real links, palace approach, lower road density, repeatability (20 seeds)");
 }
}
