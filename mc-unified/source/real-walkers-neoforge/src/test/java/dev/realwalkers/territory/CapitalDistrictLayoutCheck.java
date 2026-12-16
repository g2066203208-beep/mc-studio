package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;
class CapitalDistrictLayoutCheck {
 public static void main(String... args){
   var b=new Cell(0,0);var a=new Cell(10,0);
   var rows=new TreeMap<Cell,Survey>();
   for(int x=-10;x<=10;x++)for(int z=-9;z<=9;z++){
     var c=new Cell(x,z);rows.put(c,new Survey(c,c.equals(b)?Use.PLAZA:c.equals(a)?Use.OLD_STREET:Use.VACANT,64,EnumSet.allOf(Side.class)));
   }
   for(int n=0;n<100;n++){
     var p=plan(n,rows.values(),b,List.of(new Gate("east",a)),c->true);
     try{
       var s=CapitalDistrictLayout.sites(p,rows);var plots=new HashSet<Cell>();
       for(var site:s)for(var xy:site.parcels())if(!plots.add(xy)||p.roads().containsKey(xy))throw new AssertionError("overlap "+xy);
       System.out.println("PASS "+n+" "+s.size()+" "+plots.size());
     }catch(IllegalStateException ex){throw new AssertionError("seed "+n,ex);}
   }
 }
}
