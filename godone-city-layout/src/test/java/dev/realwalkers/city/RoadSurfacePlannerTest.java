package dev.realwalkers.city;

import java.util.*;
import static dev.realwalkers.city.RoadSurfacePlanner.*;

public final class RoadSurfacePlannerTest {
    public static void main(String[] args){
        var tiles=new HashMap<Point,Terrain>();
        var coarse=Set.of(new CityPlanner.Point(0,0),new CityPlanner.Point(1,0));
        for(int x=0;x<32;x++)for(int z=0;z<16;z++)
            tiles.put(new Point(x,z),new Terrain(64,z>=4&&z<=10));
        var a=new Point(4,7);var b=new Point(27,7);
        var road=RoadSurfacePlanner.route(a,b,tiles,coarse,5,20000).orElseThrow();
        if(road.size()!=24||road.stream().anyMatch(k->k.point().z()!=7))throw new AssertionError(road);
        for(int z=0;z<16;z++)tiles.put(new Point(16,z),new Terrain(63,false));
        if(RoadSurfacePlanner.route(a,b,tiles,coarse,5,20000).isPresent())throw new AssertionError("crossed protected river");
        System.out.println("GODONE_ROAD_FINE_TEST_OK width=5; dry coast accepted, full water barrier refused");
    }
}
