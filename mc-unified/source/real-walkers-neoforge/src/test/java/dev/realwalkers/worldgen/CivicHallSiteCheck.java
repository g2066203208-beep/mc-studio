package dev.realwalkers.worldgen;
import dev.realwalkers.territory.TerritoryHundredPlan;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;
public class CivicHallSiteCheck {
 public static void main(String[] args){
  int halls=0,large=0,compact=0;
  for(int q=0;q<16;q++){
   long seed=q==0?177361:q*1069L;
   var claims=TerritoryHundredPlan.make(seed,-15,-15,k->false);
   for(int i=0;i<claims.size();i++){
    var c=claims.get(i);var plan=OldTownRoadPlan.forClaim(c,seed,i,true);var h=plan.hall;
    if(h==null)throw new AssertionError("No civic plot "+c.id());
    int accesses=0;
    for(int dz=0;dz<h.size();dz++)for(int dx=0;dx<h.size();dx++){
     int x=h.x()+dx,z=h.z()+dz;
     if(!c.owns(x,z)||edge(c,x,z)!=0||plan.road(x,z))throw new AssertionError("Civic plot intersects street or outer wall");
     var p=parcel(c,x,z,seed,i,10);
     if(p.use()!=CityFirstLayout.Use.HALL)throw new AssertionError("Wrong civic use");
     if(h.portChunk(x,z)){
      if(!plan.road(x+p.faceX(),z+p.faceZ()))throw new AssertionError("Missing civic avenue");
      accesses++;
     }
    }
    if(accesses!=1)throw new AssertionError("No single clear public access");
    if(h.size()==4)large++;else compact++;
    if(i==0&&q==0){System.out.println("SPRING_CIVIC_SITE "+h);if(h.size()!=4)throw new AssertionError("Capital lost size");}
    halls++;
   }
  }
  System.out.printf("GODONE_CIVIC_SITE_PASS halls=%d large=%d compact=%d%n",halls,large,compact);
 }
}
