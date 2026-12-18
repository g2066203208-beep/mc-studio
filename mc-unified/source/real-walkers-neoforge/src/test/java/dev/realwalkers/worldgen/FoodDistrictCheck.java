package dev.realwalkers.worldgen;
import java.util.*;
import dev.realwalkers.territory.TerritoryHundredPlan;
public final class FoodDistrictCheck{
 public static void main(String[] args){
  int n=0,minFields=99,minPens=99;
  for(int a=0;a<5;a++){
   long seed=a==0?177361:8731L*a;
   var all=TerritoryHundredPlan.make(seed,-15,-15,v->false);
   for(int f=0;f<all.size();f++){
    var c=all.get(f);var plan=OldTownRoadPlan.forClaim(c,seed,f,true,true,true,true);var z=plan.food(seed,f);
    if(z.fields().isEmpty()||z.paddocks().isEmpty())throw new AssertionError("Missing production lot "+c.id());
    var used=new HashSet<net.minecraft.world.level.ChunkPos>();
    for(var list:List.of(z.fields(),z.paddocks()))for(var q:list)
      if(!used.add(q)||!c.owns(q.x,q.z)||plan.road(q.x,q.z)||plan.hall!=null&&plan.hall.owns(q.x,q.z)||
         plan.chapel!=null&&plan.chapel.owns(q.x,q.z)||plan.precinct!=null&&plan.precinct.owns(q.x,q.z)||
         plan.market!=null&&plan.market.owns(q.x,q.z)||plan.inn!=null&&plan.inn.owns(q.x,q.z))
          throw new AssertionError("Invalid production lot "+q+" "+c.id());
    if(a==0&&f==0)System.out.println("SPRING_FOOD fields="+z.fields().size()+" ranch="+z.paddocks().size()+" "+FoodDistrict.pins(z,75));
    minFields=Math.min(minFields,z.fields().size());minPens=Math.min(minPens,z.paddocks().size());n++;
   }
  }
  System.out.println("FOOD_DISTRICT_PASS towns="+n+" minFieldChunks="+minFields+" minRanchChunks="+minPens);
 }
}
