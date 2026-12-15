package dev.realwalkers.city;

import java.util.*;

/** Converts a fully surveyed, chunk-contained ring to continuous stepped wall columns.
 * Conditions are checked for the entire ring before a single construction module is released.
 */
public final class ExteriorWallBuildPlan {
    private ExteriorWallBuildPlan(){}
    public record Surface(CityPlanner.Point point,int y,boolean dry,boolean spare){}
    public record Wall(CityPlanner.Point point,int baseY,int topY,boolean gateway){}
    public record Result(List<CityChunkModules.Segment<Wall>> batches,String status,int unsafe,int missing){}
    public static Result design(List<CityChunkModules.Segment<CityPlanner.Point>> footprint,
            Collection<Surface> surveyed, CityPlanner.Edge approach) {
        var ground=new HashMap<CityPlanner.Point,Surface>();
        for(var s:surveyed)if(ground.putIfAbsent(s.point(),s)!=null)throw new IllegalArgumentException("Duplicate terrain sample");
        var points=new HashSet<CityPlanner.Point>();
        for(var module:footprint)for(var p:module.pieces()){
            if((p.x()>>4)!=module.chunk().x()||(p.z()>>4)!=module.chunk().z()||!points.add(p))
                throw new IllegalArgumentException("Wall position is outside its module or duplicated");
        }
        if(points.isEmpty())return new Result(List.of(),"NO_PERIMETER",0,0);
        int missing=0,unsafe=0;
        for(var p:points){
            var s=ground.get(p);
            if(s==null){missing++;continue;}
            if(!s.dry()||!s.spare())unsafe++;
        }
        if(missing>0||unsafe>0)return new Result(List.of(),"NEEDS_ADAPTIVE_ROUTE",unsafe,missing);
        // No gate gets guessed on a cliff or in a corner. Find one uninterrupted five-block opening.
        var gates=new HashSet<CityPlanner.Point>();
        var candidates=points.stream().sorted(Comparator.comparingLong((CityPlanner.Point p)->approach==null?0:
            Math.abs((long)p.x()-(16L*approach.point().x()+8))+Math.abs((long)p.z()-(16L*approach.point().z()+8)))
            .thenComparingInt(CityPlanner.Point::x).thenComparingInt(CityPlanner.Point::z)).toList();
        for(var p:candidates){
            if(!gates.isEmpty())break;
            for(boolean xAxis:new boolean[]{true,false}){
                int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;
                var run=new ArrayList<CityPlanner.Point>();
                for(int i=-2;i<=2;i++){
                    var n=new CityPlanner.Point(p.x()+(xAxis?i:0),p.z()+(xAxis?0:i));var g=ground.get(n);
                    if(g==null||!points.contains(n))break;
                    var shoulderA=new CityPlanner.Point(n.x()+(xAxis?0:1),n.z()+(xAxis?1:0));
                    var shoulderB=new CityPlanner.Point(n.x()-(xAxis?0:1),n.z()-(xAxis?1:0));
                    if(points.contains(shoulderA)||points.contains(shoulderB))break;
                    low=Math.min(low,g.y());high=Math.max(high,g.y());run.add(n);
                }
                if(run.size()==5&&high-low<=1){gates.addAll(run);break;}
            }
        }
        if(gates.isEmpty())return new Result(List.of(),"NO_SAFE_GATE",0,0);
        var walls=new ArrayList<Wall>();
        for(var p:candidates){
            int y=ground.get(p).y(),high=y;
            for(var d:CityPlanner.Side.values()){
                var n=d.from(p);
                if(points.contains(n))high=Math.max(high,ground.get(n).y());
            }
            // Overlap adjacent solid columns on a slope. A sudden ledge requires a redesigned run.
            if(high-y>4)return new Result(List.of(),"NEEDS_ADAPTIVE_ROUTE",1,0);
            walls.add(new Wall(p,y+1,high+5,gates.contains(p)));
        }
        return new Result(CityChunkModules.partition(walls,w->w.point().x(),w->w.point().z()),"DESIGN_READY",0,0);
    }
}
