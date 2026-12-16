package dev.realwalkers.territory;
public final class FactionStreetPlanCheck {
 public static void main(String[] args){
  var p=FactionStreetPlan.build();int pots=0,walk=0;
  for(var e:p.entrySet()){
   var v=e.getKey();var t=e.getValue();
   if(Math.abs(v.lane())<=5 && v.rise()<6)throw new AssertionError("city furniture or structure intrudes on wagon route");
   if(p.get(new FactionStreetPlan.Position(v.station(),-v.lane(),v.rise()))!=t)throw new AssertionError("mismatched street sides");
   if(t==FactionStreetPlan.Part.SHRUB||t==FactionStreetPlan.Part.FLOWERING_SHRUB||t==FactionStreetPlan.Part.RED_FLOWER||t==FactionStreetPlan.Part.WHITE_FLOWER)pots++;
   if(t==FactionStreetPlan.Part.TIMBER)walk++;
  }
  if(pots!=8||walk<300)throw new AssertionError("street features absent "+pots+" "+walk);
  System.out.println("PASS: "+p.size()+" symmetric street placements, "+pots+" pots, "+walk+" dry timber pavement blocks, 11x5 clear from all props");
 }
}
