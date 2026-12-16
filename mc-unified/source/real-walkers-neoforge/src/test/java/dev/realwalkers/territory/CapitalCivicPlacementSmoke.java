package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.CapitalCivicPlacementPlan.*;
public final class CapitalCivicPlacementSmoke{
 public static void main(String[] args){
  var market=new Plot(0,0);var open=new HashSet<Plot>();var road=new HashSet<Plot>();
  for(int x=-8;x<=8;x++)for(int z=-3;z<=3;z++)
      if(z==0)road.add(new Plot(x,z));else open.add(new Plot(x,z));
  var occupied=Set.of(new Plot(1,1),new Plot(-1,-1),new Plot(5,1));
  for(int i=0;i<12;i++){
   var p=choose(i,market,open,road,occupied,c->c.anchor().x()!=0);
   if(!p.pending().isEmpty()||p.placements().size()!=4)throw new AssertionError(p.pending());
   var used=new HashSet<>(occupied);
   for(var spot:p.placements()){
    if(spot.anchor().x()==0||!road.containsAll(spot.front()))throw new AssertionError("frontage");
    for(var lot:spot.footprint())if(!used.add(lot)||road.contains(lot))throw new AssertionError("collision");
   }
  }
  if(choose(0,market,open,road,occupied,p->false).pending().size()!=4)throw new AssertionError("preflight");
  System.out.println("Civic land selection PASS (12 seeds, reserved lots, native preflight and reachable fronts)");
 }
}
