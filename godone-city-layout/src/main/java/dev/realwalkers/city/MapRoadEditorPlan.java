package dev.realwalkers.city;

import java.util.*;
/** Exact user waypoints -> block-contiguous centreline -> existing Godone trade road footprint. */
public final class MapRoadEditorPlan {
    public static final int MAX_POINTS=32, MAX_LENGTH=512, MAX_BLOCK_COORD=29_999_980;
    private MapRoadEditorPlan(){}
    public static List<RoadSurfacePlanner.Point> line(List<RoadSurfacePlanner.Point> points) {
        return line(points,MAX_LENGTH);
    }
    private static List<RoadSurfacePlanner.Point> line(List<RoadSurfacePlanner.Point> points,int maxLength) {
        if(points.size()<2 || points.size()>MAX_POINTS)throw new IllegalArgumentException("2–32 waypoints are required.");
        var trail=new ArrayList<RoadSurfacePlanner.Point>(); var unique=new HashSet<RoadSurfacePlanner.Point>();
        long total=0;
        for(int i=0;i<points.size();i++){
            var b=points.get(i);
            if(Math.abs((long)b.x())>MAX_BLOCK_COORD || Math.abs((long)b.z())>MAX_BLOCK_COORD)
                throw new IllegalArgumentException("Waypoint exceeds world coordinate bounds.");
            if(i==0){trail.add(b);unique.add(b);continue;}
            var a=points.get(i-1);
            long dx=(long)b.x()-a.x(), dz=(long)b.z()-a.z(), ax=Math.abs(dx), az=Math.abs(dz);
            if(ax+az==0)throw new IllegalArgumentException("Consecutive waypoints coincide.");
            total+=ax+az;
            if(total>maxLength)throw new IllegalArgumentException("Road centreline limit: "+maxLength+" blocks per build.");
            // Ordered crossings of each half-block grid line avoid disconnected diagonal steps.
            int x=a.x(), z=a.z();long ix=0,iz=0;
            while(ix<ax||iz<az) {
                if(ix<ax && (iz==az || (2*ix+1)*az<=(2*iz+1)*ax)) {x+=Long.signum(dx);ix++;}
                else {z+=Long.signum(dz);iz++;}
                var p=new RoadSurfacePlanner.Point(x,z);
                if(!unique.add(p))throw new IllegalArgumentException("The route doubles back or crosses itself.");
                trail.add(p);
            }
            if(x!=b.x()||z!=b.z())throw new IllegalStateException("Waypoint not reached.");
        }
        return List.copyOf(trail);
    }
    public static List<TradePavingPlan.Paver> footprint(List<RoadSurfacePlanner.Point> points,int groundY) {
        return footprint(points,groundY,2);
    }

    public static List<TradePavingPlan.Paver> footprint(List<RoadSurfacePlanner.Point> points,int groundY,int halfWidth) {
        return footprint(points,groundY,halfWidth,MAX_LENGTH);
    }

    static List<TradePavingPlan.Paver> footprint(List<RoadSurfacePlanner.Point> points,int groundY,int halfWidth,int maxLength) {
        if(maxLength<MAX_LENGTH||maxLength>4096)throw new IllegalArgumentException("Road module length outside bounds");
        if(halfWidth<1||halfWidth>8)throw new IllegalArgumentException("Road half-width outside module bounds");
        var centre=line(points,maxLength);
        var surface=new HashMap<RoadSurfacePlanner.Point,RoadSurfacePlanner.Terrain>();
        var g=new RoadSurfacePlanner.Terrain(groundY,true);
        for(var p:centre)for(int x=-halfWidth;x<=halfWidth;x++)for(int z=-halfWidth;z<=halfWidth;z++)
            surface.put(new RoadSurfacePlanner.Point(p.x()+x,p.z()+z),g);
        return TradePavingPlan.plan(centre.stream().map(p->new RoadSurfacePlanner.Step(p,groundY)).toList(),surface,Set.of(),halfWidth)
            .orElseThrow(()->new IllegalArgumentException("Existing five-wide trade-road module cannot join these points."));
    }
}
