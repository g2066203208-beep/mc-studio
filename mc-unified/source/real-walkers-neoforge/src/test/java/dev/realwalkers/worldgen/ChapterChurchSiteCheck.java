package dev.realwalkers.worldgen;
import dev.realwalkers.territory.TerritoryHundredPlan;
public final class ChapterChurchSiteCheck {
 public static void main(String[] args){
  int checked=0,full=0;
  for(int k=0;k<12;k++){
   long seed=k==0?177361:k*3119L;
   var make=TerritoryHundredPlan.make(seed,-15,-15,i->false);
   for(int f=0;f<make.size();f++){
    var c=make.get(f);var p=OldTownRoadPlan.forClaim(c,seed,f,true,true);var chap=p.chapel;
    if(p.hall==null||chap==null)throw new AssertionError("Unsited public building: "+c.id());
    if(chap.size()==3)full++;
    int street=0;
    for(int z=chap.z();z<chap.z()+chap.size();z++)for(int x=chap.x();x<chap.x()+chap.size();x++){
     if(p.hall.owns(x,z)||!c.owns(x,z)||p.road(x,z)||
       ClaimCityLayout.parcel(c,x,z,seed,f,13).use()!=CityFirstLayout.Use.CHAPEL)throw new AssertionError("Plot overlaps");
     if(chap.portChunk(x,z)&&p.road(x+chap.dx(),z+chap.dz()))street++;
    }
    if(street!=1)throw new AssertionError("No clear church plaza access");
    if(k==0&&f==0)System.out.println("SPRING_CHURCH_SITE "+chap);
    checked++;
   }
  }
  System.out.println("GODONE_CHURCH_SITE_PASS checked="+checked+" full="+full);
 }
}
