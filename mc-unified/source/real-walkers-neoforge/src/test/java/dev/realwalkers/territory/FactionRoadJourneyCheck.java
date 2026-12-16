package dev.realwalkers.territory;
public final class FactionRoadJourneyCheck {
 public static void main(String[] args){
  for(int s=FactionRoadJourney.FIRST;s<FactionRoadJourney.END;s++){
   if(s>FactionRoadJourney.FIRST&&Math.abs(FactionRoadJourney.center(s)-FactionRoadJourney.center(s-1))>1)throw new AssertionError("broken curve");
   for(int lane=-5;lane<=5;lane++){
    var t=FactionRoadJourney.road(s,lane,s,FactionRoadJourney.center(s)+lane,375);
    if(t==null)throw new AssertionError("hole in 11-wide route");
    if(FactionRoadJourney.water(s,FactionRoadJourney.center(s)+lane)&&(s<FactionRoadJourney.BRIDGE_START||s>FactionRoadJourney.BRIDGE_END))
       throw new AssertionError("water crossing outside deck");
   }
  }
  for(int s=87;s<240;s++){
   if(FactionRoadJourney.center(s)!=FactionRoadJourney.center(87))throw new AssertionError("engineered alignment");
   if(s>120&&s<136)continue;
   for(long seed:new long[]{-90,99,9201})for(int lane=-5;lane<=5;lane++){
    var a=FactionRoadJourney.road(s,lane,s,202+lane,seed);
    var b=FactionRoadJourney.road(s,-lane,s,202-lane,100);
    if(a!=b)throw new AssertionError("random asymmetry");
   }
   if(FactionRoadJourney.road(s,6,s,202,91)!=null)throw new AssertionError("ragged engineered shoulder");
  }
  for(int s:new int[]{-39,10,81,101,181,226})System.out.println(s+" "+FactionRoadJourney.road(s,0,s,FactionRoadJourney.center(s),375));
  System.out.println("PASS: continuous 288x11 route, gentle plan curve, deck covers all wet crossings");
 }
}
