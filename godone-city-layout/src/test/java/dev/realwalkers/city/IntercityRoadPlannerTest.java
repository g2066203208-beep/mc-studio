package dev.realwalkers.city;
import java.util.*;
import dev.realwalkers.city.CityPlanner.*;

public final class IntercityRoadPlannerTest {
    private static City city(String id,int x,Side side,boolean unknown){
        var p=new Point(x,0);
        var gate=new Edge(p,side,unknown);
        return new City(id,p,List.of(new Cell(p,70,Use.CIVIC)),List.of(gate),gate,new Bounds(x,0,x,0));
    }
    private static void need(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        var left=city("left",0,Side.EAST,false);
        var right=city("right",8,Side.WEST,false);
        var plan=new Plan(71,List.of(left,right),List.of());
        var tiles=new ArrayList<Tile>();
        for(int x=0;x<=8;x++)for(int z=-2;z<=2;z++)
            tiles.add(new Tile(x,z,70+(x==3&&z<0?7:0),x==4&&z==0,x==5&&z==-1));
        var blocked=Set.of(new Point(4,-1));
        var opt=IntercityRoadPlanner.Options.gentle();
        var r=IntercityRoadPlanner.route(plan,"left","right",tiles,blocked,opt);
        need(r.status()==IntercityRoadPlanner.Status.FOUND);
        need(r.path().getFirst().equals(new Point(0,0)) && r.path().get(1).equals(new Point(1,0))
          &&r.path().getLast().equals(new Point(8,0)) && r.path().get(r.path().size()-2).equals(new Point(7,0)));
        need(r.maxRise()==0 && r.distanceChunks()==10 && !r.path().contains(new Point(4,0)));
        Collections.reverse(tiles);
        need(r.equals(IntercityRoadPlanner.route(plan,"left","right",tiles,blocked,opt)));
        need(IntercityRoadPlanner.route(plan,"left","right",tiles,Set.of(new Point(1,0)),opt).status()==IntercityRoadPlanner.Status.BLOCKED_GATE);
        need(IntercityRoadPlanner.route(plan,"left","right",tiles,blocked,new IntercityRoadPlanner.Options(3,8,4,1)).status()==IntercityRoadPlanner.Status.SEARCH_LIMIT);
        need(IntercityRoadPlanner.route(plan,"left","right",tiles.stream().filter(t->t.x()!=4).toList(),blocked,opt).status()==IntercityRoadPlanner.Status.NO_CORRIDOR);
        need(IntercityRoadPlanner.route(new Plan(71,List.of(city("left",0,Side.EAST,true),right),List.of()),"left","right",tiles,blocked,opt).status()==IntercityRoadPlanner.Status.UNSURVEYED_GATE);
        System.out.println("Intercity A*: deterministic surveyed gate-to-gate route, hazards, slope, unknowns, and budget passed.");
    }
}
