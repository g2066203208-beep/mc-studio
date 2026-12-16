package dev.realwalkers.territory;
import java.util.*;
public final class FactionRoadGraphCheck {
 public static void main(String[] args) {
  long pairs=0;
  for(long seed:new long[]{1,731,9988,-19991}){
   var towns=TerritoryHundredPlan.make(seed,24,24,pos->false);
   var roads=FactionRoadGraph.build(towns);
   if(roads.links().size()!=119||!roads.links().equals(FactionRoadGraph.build(towns.reversed()).links()))throw new AssertionError("stable links");
   for(var a:towns)for(var b:towns){
    var path=roads.route(a.id(),b.id());
    if(path.isEmpty()||!path.getFirst().equals(a.id())||!path.getLast().equals(b.id()))throw new AssertionError(a.id()+"->"+b.id());
    pairs++;
   }
   for(var l:roads.links())for(int i=1;i<l.points().size();i++){
    var p=l.points().get(i-1);var q=l.points().get(i);
    if((p.x()==q.x())==(p.z()==q.z()))throw new AssertionError("broken segment");
   }
  }
  System.out.println("PASS: "+pairs+" ordered routes; 119 deterministic links per world");
 }
}
