package dev.realwalkers.territory;
import java.util.*;
import java.io.*;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;
public final class GodoneCityProfileSmoke {
 static void okay(boolean b,Object msg){if(!b)throw new AssertionError(msg);}
 static GodoneCityProfile mechanical(){
  return GodoneCityProfile.read(new StringReader("""
    {"id":"mechanical","layout":{"vehicleWidth":9,"pedestrianWidth":5,"minBuiltPermille":320,
      "maxBuiltPermille":575,"minHousingPermille":120,"minimumShops":3,"minimumWorkshops":16,"organic":true}}
    """));
 }
 public static void main(String[] args)throws Exception{
  var m=args.length==0?mechanical():CityProfileBinding.load("mechanical");var v=new GodoneCityProfile("village",GodoneCityProfile.LEGACY_VILLAGE);
  var center=new Cell(11,11);var east=new Cell(22,11);var north=new Cell(11,0);
  var held=new Cell(4,4);var rows=new ArrayList<Survey>();
  for(int z=0;z<23;z++)for(int x=0;x<23;x++){
   var c=new Cell(x,z);var role=c.equals(center)?Use.PLAZA:c.equals(held)?Use.PROTECTED:
        x==11||c.equals(east)?Use.OLD_STREET:Use.VACANT;
   rows.add(new Survey(c,role,64,EnumSet.allOf(Side.class)));
  }
  var ports=List.of(new Gate("north",north),new Gate("east",east));
  for(int seed=0;seed<10;seed++){
   var mech=m.plan(seed,rows,center,ports,p->true,null);
   var medieval=v.plan(seed,rows,center,ports,p->true,null);
   okay(medieval.equals(VillageCapitalInteriorPlan.plan(seed,rows,center,ports,p->true)), "legacy plans changed");
   okay(mech.status()==Status.READY,mech.status());
   okay(mech.lots().values().stream().filter(x->x.place()==Place.WORKSHOP).count()>=16,"manufacturing quota");
   okay(mech.gatePaths().size()==2&&!mech.lots().containsKey(held)&&!mech.roads().containsKey(held),"passage & reserve");
   for(var lot:mech.lots().values())okay(mech.roads().containsKey(lot.cell().move(lot.facing())),"isolated factory/door");
  }
  boolean bad=false;try{new GodoneCityProfile.Layout(8,5,350,580,170,3,1,true);}catch(IllegalArgumentException e){bad=true;}
  okay(bad,"even lane width must be rejected");System.out.println("Godone shared city profiles PASS: 10 seeds, village stability and 16+ industry lots");
 }
}
