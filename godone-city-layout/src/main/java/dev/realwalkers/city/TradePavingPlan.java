package dev.realwalkers.city;

import java.util.*;

/** Produces the exact blocks of a five-wide, surface-only commercial main road. */
public final class TradePavingPlan {
    private TradePavingPlan() {}
    public record Paver(RoadSurfacePlanner.Point point,int y,boolean shoulder) {}

    public static Optional<List<Paver>> plan(List<RoadSurfacePlanner.Step> path,
             Map<RoadSurfacePlanner.Point,RoadSurfacePlanner.Terrain> surveyed,
             Set<CityPlanner.Point> reservedChunks) {
        return plan(path,surveyed,reservedChunks,2);
    }

    /** halfWidth=2 preserves the F8 five-block standard; wider modules use the same seams. */
    public static Optional<List<Paver>> plan(List<RoadSurfacePlanner.Step> path,
             Map<RoadSurfacePlanner.Point,RoadSurfacePlanner.Terrain> surveyed,
             Set<CityPlanner.Point> reservedChunks,int halfWidth) {
        if(halfWidth<1||halfWidth>8||path.size()<2)return Optional.empty();
        var footprint=new LinkedHashMap<RoadSurfacePlanner.Point,Paver>();
        var seen=new HashSet<RoadSurfacePlanner.Point>();
        var previous=path.getFirst();
        for(int i=0;i<path.size();i++){
            var s=path.get(i);
            if(!seen.add(s.point()))return Optional.empty();
            var next=path.get(Math.min(i+1,path.size()-1));
            if(i>0 && (!cardinal(previous,s)||Math.abs(previous.y()-s.y())>1))return Optional.empty();
            int ax=Integer.signum(s.point().x()-previous.point().x()),az=Integer.signum(s.point().z()-previous.point().z());
            int bx=Integer.signum(next.point().x()-s.point().x()),bz=Integer.signum(next.point().z()-s.point().z());
            if(i==0 || i==path.size()-1 || ax==bx && az==bz) {
                int dx=i==0?bx:ax,dz=i==0?bz:az;
                for(int w=-halfWidth;w<=halfWidth;w++)
                    if(!include(s,-dz*w,dx*w,Math.abs(w)==halfWidth,surveyed,reservedChunks,footprint))return Optional.empty();
            }else{
                for(int x=-halfWidth;x<=halfWidth;x++)for(int z=-halfWidth;z<=halfWidth;z++)
                    if(!include(s,x,z,Math.max(Math.abs(x),Math.abs(z))==halfWidth,surveyed,reservedChunks,footprint))return Optional.empty();
            }
            previous=s;
        }
        return Optional.of(List.copyOf(footprint.values()));
    }

    /** Layout only: callers may persist, validate and place each consecutive chunk module separately. */
    public static List<CityChunkModules.Segment<Paver>> modules(List<Paver> paving) {
        return CityChunkModules.partition(paving,p->p.point().x(),p->p.point().z());
    }

    private static boolean cardinal(RoadSurfacePlanner.Step a,RoadSurfacePlanner.Step b){
        return Math.abs((long)a.point().x()-b.point().x())+Math.abs((long)a.point().z()-b.point().z())==1;
    }

    private static boolean include(RoadSurfacePlanner.Step s,int x,int z,boolean shoulder,
            Map<RoadSurfacePlanner.Point,RoadSurfacePlanner.Terrain> survey,Set<CityPlanner.Point> reserved,
            Map<RoadSurfacePlanner.Point,Paver> out){
        var p=new RoadSurfacePlanner.Point(s.point().x()+x,s.point().z()+z);
        if(reserved.contains(new CityPlanner.Point(Math.floorDiv(p.x(),16),Math.floorDiv(p.z(),16))))return false;
        var t=survey.get(p);
        if(t==null||!t.dryAndUnobstructed()||Math.abs(t.y()-s.y())>1)return false;
        var old=out.get(p);
        if(old==null || old.shoulder()&&!shoulder)out.put(p,new Paver(p,t.y(),shoulder));
        return true;
    }
}
