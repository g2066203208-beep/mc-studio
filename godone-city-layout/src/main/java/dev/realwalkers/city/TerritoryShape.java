package dev.realwalkers.city;

import java.util.*;
import java.util.function.Function;

/** The city is its whole territory. Remove thin projections and preserve geography inside the outer loop. */
public final class TerritoryShape {
    private TerritoryShape(){}
    private static final Comparator<CityPlanner.Point> ORDER=Comparator.comparingInt(CityPlanner.Point::x)
        .thenComparingInt(CityPlanner.Point::z);
    public static Optional<CityPlanner.Plan> compact(CityPlanner.Plan original,
            Function<CityPlanner.Point,CityPlanner.Cell> surveyedReserve,int minimum,int maximum){
        if(original.cities().size()!=1||!original.deferred().isEmpty())return Optional.empty();
        var old=original.cities().getFirst();
        var current=new HashMap<CityPlanner.Point,CityPlanner.Cell>();
        for(var c:old.cells())current.put(c.point(),c);
        var originalOutline=ExteriorWallModules.outline(current.keySet()).orElse(null);
        if(originalOutline==null)return Optional.empty();
        for(var p:originalOutline.enclosedUnclaimed()){
            var c=surveyedReserve.apply(p);
            if(c==null||!p.equals(c.point()))return Optional.empty();
            current.put(p,c);
        }
        var thick=new HashSet<CityPlanner.Point>();
        for(var p:current.keySet()){
            boolean full=true;
            for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)
                if(!current.containsKey(new CityPlanner.Point(p.x()+x,p.z()+z)))full=false;
            if(full)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)
                thick.add(new CityPlanner.Point(p.x()+x,p.z()+z));
        }
        if(!thick.contains(old.anchor()))return Optional.empty();
        var main=new HashSet<CityPlanner.Point>();
        var queue=new ArrayDeque<CityPlanner.Point>();
        main.add(old.anchor());queue.add(old.anchor());
        while(!queue.isEmpty()){
            var p=queue.remove();
            for(var d:CityPlanner.Side.values()){
                var n=d.from(p);
                if(thick.contains(n)&&main.add(n))queue.add(n);
            }
        }
        var outline=ExteriorWallModules.outline(main).orElse(null);
        if(outline==null)return Optional.empty();
        for(var p:outline.enclosedUnclaimed()){
            if(!current.containsKey(p)){
                var c=surveyedReserve.apply(p);
                if(c==null||!p.equals(c.point()))return Optional.empty();
                current.put(p,c);
            }
            main.add(p);
        }
        if(main.size()<minimum||main.size()>maximum)return Optional.empty();
        outline=ExteriorWallModules.outline(main).orElse(null);
        if(outline==null||!outline.hasCompleteLegalInterior())return Optional.empty();
        var edges=outline.orderedExterior().stream().map(e->new CityPlanner.Edge(e.chunk(),e.side(),true)).toList();
        var gate=edges.contains(old.gate())?old.gate():edges.stream().filter(e->{
            var use=current.get(e.point()).use();
            return use!=CityPlanner.Use.WOODLAND_RESERVE&&use!=CityPlanner.Use.WATER_RESERVE;
        }).min(Comparator.comparingInt(e->Math.abs(e.point().x()-old.anchor().x())+Math.abs(e.point().z()-old.anchor().z()))).orElse(null);
        var cells=main.stream().sorted(ORDER).map(current::get).toList();
        var xs=main.stream().mapToInt(CityPlanner.Point::x).summaryStatistics();
        var zs=main.stream().mapToInt(CityPlanner.Point::z).summaryStatistics();
        var bounds=new CityPlanner.Bounds(xs.getMin(),zs.getMin(),xs.getMax(),zs.getMax());
        return Optional.of(new CityPlanner.Plan(original.seed(),List.of(new CityPlanner.City(old.id(),old.anchor(),cells,edges,gate,bounds)),List.of()));
    }
}
