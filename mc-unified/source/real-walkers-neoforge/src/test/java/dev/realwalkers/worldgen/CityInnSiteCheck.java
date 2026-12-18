package dev.realwalkers.worldgen;
import dev.realwalkers.territory.TerritoryHundredPlan;
public final class CityInnSiteCheck{
 public static void main(String[] args){
  int n=0,missing=0;
  for(int a=0;a<5;a++){
   long seed=a==0?177361:a*6379;
   var all=TerritoryHundredPlan.make(seed,-15,-15,ignored->false);
   for(int f=0;f<all.size();f++){
    var c=all.get(f);var plan=OldTownRoadPlan.forClaim(c,seed,f,true,true,true,true);var i=plan.inn;
    if(i==null){missing++;continue;}
    int roads=0;
    for(int x=i.x();x<i.x()+2;x++)for(int z=i.z();z<i.z()+2;z++){
     if(!c.owns(x,z)||plan.road(x,z)||plan.market.owns(x,z)||plan.hall!=null&&plan.hall.owns(x,z)||
        plan.chapel!=null&&plan.chapel.owns(x,z)||plan.precinct!=null&&plan.precinct.owns(x,z))throw new AssertionError("Inn overlaps "+c.id());
     if(i.portChunk(x,z)&&plan.road(x+i.dx(),z+i.dz()))roads++;
    }
    if(roads!=1)throw new AssertionError("No inn entrance "+c.id());
    if(a==0&&f==0)System.out.println("SPRING_INN "+i);
    n++;
   }
  }
  System.out.println("INN_SITE_PASS sites="+n+" noSite="+missing);
  if(missing>0)throw new AssertionError("Missing site");
 }
}
