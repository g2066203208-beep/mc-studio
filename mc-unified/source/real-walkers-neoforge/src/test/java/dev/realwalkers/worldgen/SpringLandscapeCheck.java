package dev.realwalkers.worldgen;
import java.util.*;
import dev.realwalkers.territory.TerritoryHundredPlan;
import net.minecraft.world.level.ChunkPos;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;
public final class SpringLandscapeCheck{
 public static void main(String[] args){
  for(long seed:new long[]{177361,1407,29811,6379,781337,99651}){
   var claim=TerritoryHundredPlan.make(seed,-15,-15,k->false).getFirst();
   var old=OldTownRoadPlan.forClaim(claim,seed,0,true,true,true,true,23);
   var a=OldTownRoadPlan.forClaim(claim,seed,0,true,true,true,true,24);
   var pond=a.landscape.pond;var forest=a.landscape.forest;var food=a.food(seed,0,true);
   if(pond==null||forest==null||a.hall==null||a.chapel==null||a.precinct==null||a.market==null||a.inn==null)
      throw new AssertionError("Missing district/civic site on "+seed);
   var combo=new HashSet<ChunkPos>();
   for(var region:List.of(pond.lots(),forest.lots(),food.fields(),food.paddocks())){
    for(var p:region){
     if(!combo.add(p)||a.road(p.x,p.z)||edge(claim,p.x,p.z)!=0)throw new AssertionError("Overlapping uses on "+seed+" at "+p);
     for(var s:List.of(a.hall,a.chapel,a.precinct,a.market,a.inn))if(s.owns(p.x,p.z))throw new AssertionError("Civic footprint overlapped "+p);
    }
   }
   if(!connected(food.fields())||!connected(food.paddocks()))throw new AssertionError("Disconnected food land");
   int before=0,after=0,gates=0;
   for(int z=claim.minZ();z<=claim.maxZ();z++)for(int x=claim.minX();x<=claim.maxX();x++){
    if(old.road(x,z))before++;
    if(a.road(x,z))after++;
    if(a.road(x,z)&&gate(claim,x,z)!=0)gates++;
   }
   if(after>=before||gates!=4)throw new AssertionError("Bad gate connection or no reduction "+seed+" "+gates+" "+before+":"+after);
   System.out.println("SCENIC_PASS seed="+seed+" pond="+pond.x()+","+pond.z()+" "+pond.rx()+","+pond.rz()+" forest="+forest.x()+","+forest.z()+" "+forest.lots().size()+" farm="+food.fields().size()+" ranch="+food.paddocks().size()+" street="+before+"->"+after+" foodRoute="+(FoodDistrict.route(food,a,seed,75,24)!=null));
  }
 }
 static boolean connected(List<ChunkPos> lots){
  if(lots.isEmpty())return false;
  var remainder=new HashSet<>(lots);var q=new ArrayDeque<ChunkPos>();q.add(lots.getFirst());remainder.remove(lots.getFirst());
  while(!q.isEmpty()){
   var at=q.remove();
   for(int f:new int[]{WEST,EAST,NORTH,SOUTH}){
    var n=new ChunkPos(at.x+FoodDistrict.dx(f),at.z+FoodDistrict.dz(f));
    if(remainder.remove(n))q.add(n);
   }
  }
  return remainder.isEmpty();
 }
}
