package dev.realwalkers.worldgen;
import dev.realwalkers.territory.TerritoryHundredPlan;
public class PrecinctSiteCheck {
 public static void main(String[] args){
  int n=0;
  for(int k=0;k<10;k++){
   long seed=k==0?177361:k*9181L;var claims=TerritoryHundredPlan.make(seed,-15,-15,t->false);
   for(int f=0;f<claims.size();f++){
    var c=claims.get(f);var p=OldTownRoadPlan.forClaim(c,seed,f,true,true,true);var s=p.precinct;
    if(s==null)throw new AssertionError("No precinct "+c.id());
    int road=0;
    for(int x=s.x();x<s.x()+s.size();x++)for(int z=s.z();z<s.z()+s.size();z++){
     if(!PrecinctBuilding.covers(s,x,z))continue;
     if(!c.owns(x,z)||p.road(x,z)||p.hall.owns(x,z)||p.chapel.owns(x,z))throw new AssertionError("Overlap "+c.id());
     if(s.portChunk(x,z)&&p.road(x+s.dx(),z+s.dz()))road++;
    }
    if(road!=1)throw new AssertionError("No street approach");
    if(k==0&&f==0)System.out.println("SPRING_PRECINCT "+s+" depth="+PrecinctBuilding.depth(s));
    n++;
   }
  }
  System.out.println("GODONE_PRECINCT_SITE_PASS sites="+n);
 }
}
