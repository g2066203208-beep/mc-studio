package dev.realwalkers.worldgen;
import dev.realwalkers.territory.TerritoryHundredPlan;
import static dev.realwalkers.worldgen.CityFirstLayout.Use.*;
class NeighborhoodPocketRegression {
 public static void main(String[] args){
  for(long seed:new long[]{177361,1,44,-67,2207,91038,8080809L,1781388181L}){
   var c=TerritoryHundredPlan.make(seed,-15,-15,key->false).getFirst();
   int add=0,pockets=0,routes=0;
   for(int x=c.minX();x<=c.maxX();x++)for(int z=c.minZ();z<=c.maxZ();z++){
    var a=ClaimCityLayout.parcel(c,x,z,seed,0,41);
    var b=ClaimCityLayout.parcel(c,x,z,seed,0,42);
    if(!a.equals(b)){
      if(a.use()!=GARDEN||b.use()!=HOME||a.faceX()!=b.faceX()||a.faceZ()!=b.faceZ())throw new AssertionError(seed+" "+x+","+z);
      add++;
    }
    if(NeighborhoodPocket.access(c,x,z,seed,0,b,42))pockets++;
    if(a.use()==STREET||a.use()==SQUARE) {
      int g=ClaimCityLayout.gate(c,x,z);
      var old=OrganicStreetSurface.paint(c,x,z,seed,0,g,a.use()==SQUARE,41);
      var now=OrganicStreetSurface.paint(c,x,z,seed,0,g,a.use()==SQUARE,42);
      for(int i=0;i<256;i++)if((old[i]>=2||now[i]>=2)&&old[i]!=now[i])throw new AssertionError("vehicle footprint "+seed+" "+x+","+z);
      routes++;
    }
   }
   System.out.printf("SEED %d added=%d pocket_candidates=%d unchanged_vehicle_chunks=%d%n",seed,add,pockets,routes);
  }
 }
}
