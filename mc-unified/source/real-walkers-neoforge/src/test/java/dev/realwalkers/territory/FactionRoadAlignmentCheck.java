package dev.realwalkers.territory;
import java.util.*;
public final class FactionRoadAlignmentCheck {
 public static void main(String[] args){
  var claims=TerritoryHundredPlan.make(args.length>0?Long.parseLong(args[0]):731,24,24,k->false);
  var graph=FactionRoadGraph.build(claims);
  int linksWithCurves=0,curvedSteps=0;
  for(var l:graph.links()){
   var points=FactionRoadAlignment.sample(l,claims);
   if(points.stream().anyMatch(FactionRoadAlignment.Mark::bend))linksWithCurves++;
   for(int i=1;i<points.size();i++){
    var a=points.get(i-1);var b=points.get(i);
    if(Math.hypot(a.x()-b.x(),a.z()-b.z())>.76) throw new AssertionError("footprint step gap");
    if(b.bend())curvedSteps++;
   }
   for(var at:List.of(points.getFirst(),points.getLast()))if(Math.abs(at.x()-Math.rint(at.x()))>.0001||Math.abs(at.z()-Math.rint(at.z()))>.0001)
     throw new AssertionError("gate displaced");
  }
  int pairs=0;
  for(int i=0;i<claims.size();i++)for(int j=i+1;j<claims.size();j++){
   if(graph.route(claims.get(i).id(),claims.get(j).id()).isEmpty())throw new AssertionError("isolated town");
   pairs++;
  }
  if(linksWithCurves==0)throw new AssertionError("all corners remained sharp");
  System.out.printf("PASS: %d towns, %d direct links; %d filleted links (%d curved samples); %d unordered pairs reachable%n",claims.size(),graph.links().size(),linksWithCurves,curvedSteps,pairs);
 }
}
