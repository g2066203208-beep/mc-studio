package dev.realwalkers.worldgen;

import java.util.HashSet;
import dev.realwalkers.territory.TerritoryHundredPlan;
import net.minecraft.world.level.ChunkPos;
public final class SpringFoodBeltCheck {
 public static void main(String[] args){
  for(long seed:new long[]{177361L,1407L,29811L,6379L,781337L,99651L}){
   var claims=TerritoryHundredPlan.make(seed,-15,-15,k->false);
   var c=claims.getFirst();var p=OldTownRoadPlan.forClaim(c,seed,0,true,true,true,true);
   var compact=p.food(seed,0);var wide=p.food(seed,0,true);
   if(wide.fields().size()<72||wide.paddocks().size()<57||compact.fields().size()!=20)
    throw new AssertionError("Spring did not preserve an expansive district "+seed+" "+wide.fields().size()+"/"+wide.paddocks().size());
   var used=new HashSet<ChunkPos>();
   for(var lot:wide.fields()){check(c,p,lot);if(!used.add(lot))throw new AssertionError("duplicate");}
   for(var lot:wide.paddocks()){check(c,p,lot);if(!used.add(lot))throw new AssertionError("overlap");}
   var route=FoodDistrict.route(wide,p,seed,75);
   if(route==null||route.cropTargets().isEmpty())throw new AssertionError("No regenerated potato route");
   var other=claims.get(1);var p2=OldTownRoadPlan.forClaim(other,seed,1,true,true,true,true);
   if(p2.food(seed,1,true).broad())throw new AssertionError("Spring profile leaked to another city");
   int fieldRun=longestAxis(wide.fields()),pastureRun=longestAxis(wide.paddocks());
   if(Math.min(fieldRun,pastureRun)<6)throw new AssertionError("Skinny plot "+seed);
   System.out.println("SPRING_WIDE_PASS seed="+seed+" farms="+wide.fields().size()+" ranch="+wide.paddocks().size()+" straightFieldRun="+fieldRun+" straightRanchRun="+pastureRun+" roadNodes="+route.innWaypoints().size());
  }
 }
 static void check(TerritoryHundredPlan.Claim c,OldTownRoadPlan p,ChunkPos q){
  if(!c.owns(q.x,q.z)||p.road(q.x,q.z)||ClaimCityLayout.edge(c,q.x,q.z)!=0||
     owns(p.hall,q)||owns(p.chapel,q)||owns(p.precinct,q)||owns(p.market,q)||owns(p.inn,q))
    throw new AssertionError("Occupied parcel "+q);
 }
 static boolean owns(CivicHallSite s,ChunkPos q){return s!=null&&s.owns(q.x,q.z);}
 static int longestAxis(java.util.List<ChunkPos> points){
  var set=new HashSet<>(points);int longest=0;
  for(var p:points)for(boolean x:new boolean[]{true,false}){
   int i=1;
   while(set.contains(new ChunkPos(p.x+(x?i:0),p.z+(x?0:i))))i++;
   longest=Math.max(longest,i);
  }
  return longest;
 }
}
