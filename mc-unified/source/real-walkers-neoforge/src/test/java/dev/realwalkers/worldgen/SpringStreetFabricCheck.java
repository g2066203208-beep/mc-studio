package dev.realwalkers.worldgen;
import dev.realwalkers.territory.TerritoryHundredPlan;
public final class SpringStreetFabricCheck {
 public static void main(String[] args){
  for(long seed:new long[]{177361,1407,29811,6379,781337,99651}){
   var c=TerritoryHundredPlan.make(seed,-15,-15,k->false).getFirst();
   int old=0,fresh=0;
   for(int x=c.minX();x<=c.maxX();x++)for(int z=c.minZ();z<=c.maxZ();z++){
    var a=ClaimCityLayout.parcel(c,x,z,seed,0,24);
    var b=ClaimCityLayout.parcel(c,x,z,seed,0,25);
    int u=x-(c.centerX()>>4),v=z-(c.centerZ()>>4);
    if(a.use()==CityFirstLayout.Use.HOME)old+=DenseTownFabric.rows(u,v,a,24)?2:1;
    if(b.use()==CityFirstLayout.Use.HOME)fresh+=DenseTownFabric.rows(u,v,b,25)?2:1;
    if(a.use()!=b.use()&&!(a.use()==CityFirstLayout.Use.GARDEN&&b.use()==CityFirstLayout.Use.HOME))
     throw new AssertionError("Infill altered a protected district "+seed);
   }
   if(fresh<=old)throw new AssertionError(seed+" no extra homes");
   System.out.println("STREET_FABRIC_PASS seed="+seed+" dwellings="+old+"->"+fresh);
  }
 }
}
