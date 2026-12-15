package dev.realwalkers.city;
import java.util.*;
public final class TradePavingPlanTest {
    static RoadSurfacePlanner.Point pt(int x,int z){return new RoadSurfacePlanner.Point(x,z);}
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        var surface=new HashMap<RoadSurfacePlanner.Point,RoadSurfacePlanner.Terrain>();
        for(int x=0;x<16;x++)for(int z=0;z<16;z++)surface.put(pt(x,z),new RoadSurfacePlanner.Terrain(64,true));
        var path=List.of(new RoadSurfacePlanner.Step(pt(4,4),64),new RoadSurfacePlanner.Step(pt(5,4),64),new RoadSurfacePlanner.Step(pt(5,5),64));
        var paved=TradePavingPlan.plan(path,surface,Set.of()).orElseThrow();
        check(paved.size()==25);
        check(paved.stream().anyMatch(v->v.point().equals(pt(4,4))&&!v.shoulder()));
        check(TradePavingPlan.plan(path,surface,Set.of(new CityPlanner.Point(0,0))).isEmpty());
        surface.put(pt(7,6),new RoadSurfacePlanner.Terrain(64,false));
        check(TradePavingPlan.plan(path,surface,Set.of()).isEmpty());
        surface.remove(pt(7,6));
        check(TradePavingPlan.plan(path,surface,Set.of()).isEmpty());
        System.out.println("Commercial surface footprint checks passed");
    }
}
