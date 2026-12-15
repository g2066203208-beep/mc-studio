package dev.realwalkers.city;
import java.util.*;
import static dev.realwalkers.city.TerritoryClaimGrid.*;
public class TerritoryClaimGridCheck {
    static void ok(boolean pass){if(!pass)throw new AssertionError();}
    static void rejects(Runnable f){try{f.run();}catch(IllegalArgumentException ex){return;}throw new AssertionError();}
    public static void main(String[] args){
        var villages=fromWalls(List.of(new Site("qicheng",0,160,25),new Site("mechanical",0,-160,25)));
        ok(villages.size()==2);
        for(var t:villages){ok(t.chunks().size()==16);ok(t.edges().size()==16);}
        ok("qicheng".equals(ownerAt(villages,-32,128)));
        ok("mechanical".equals(ownerAt(villages,-32,-192)));
        ok(ownerAt(villages,-33,128)==null&&ownerAt(villages,0,0)==null);
        var ring=new HashSet<CityPlanner.Point>();
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)if(x!=0||z!=0)ring.add(new CityPlanner.Point(x,z));
        rejects(()->perimeter(ring));ring.add(new CityPlanner.Point(0,0));ok(perimeter(ring).size()==12);
        rejects(()->perimeter(Set.of(new CityPlanner.Point(-1,-1),new CityPlanner.Point(0,0))));
        rejects(()->fromWalls(List.of(new Site("a",0,0,25),new Site("b",10,10,25))));
        System.out.println("PASS two 16-chunk villages; negative chunk edges; midpoint unclaimed; holes, detached fragments and overlap rejected");
    }
}
