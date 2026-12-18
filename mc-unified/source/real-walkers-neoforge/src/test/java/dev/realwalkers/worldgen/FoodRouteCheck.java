package dev.realwalkers.worldgen;
import dev.realwalkers.territory.TerritoryHundredPlan;
import net.minecraft.world.level.ChunkPos;
public final class FoodRouteCheck{
 public static void main(String[] args){
  int n=0;
  for(int s=0;s<5;s++){
   long seed=s==0?177361L:s*8731L;var cities=TerritoryHundredPlan.make(seed,-15,-15,v->false);
   for(int f=0;f<cities.size();f++){
    var town=cities.get(f);var p=OldTownRoadPlan.forClaim(town,seed,f,true,true,true,true);
    var district=p.food(seed,f);var route=FoodDistrict.route(district,p,seed,75);
    if(route==null)throw new AssertionError("No render-independent delivery route from "+town.id());
    if(route.innWaypoints().size()<4||route.cropTargets().isEmpty())throw new AssertionError("Empty delivery addresses");
    for(var node:route.innWaypoints())
     if(!town.owns(new ChunkPos(node).x,new ChunkPos(node).z))throw new AssertionError("Delivery routed outside city");
    n++;
    if(s==0&&f==0)System.out.println("SPRING_FOOD_ROUTE roadAndDoors="+route.innWaypoints().size()+" seedPatch="+route.farmEntry());
   }
  }
  System.out.println("FOOD_ROUTE_PASS routes="+n);
 }
}
