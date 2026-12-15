package dev.realwalkers.city;

import java.util.*;

/** Defines two full-scale city territories and selects facing road exits. Does not build cities. */
public final class CommercialCityEndpoints {
    private CommercialCityEndpoints(){}
    public record Plan(CityPlanner.City first, CityPlanner.City second) {}
    public static Optional<Plan> define(long seed, CityPlanner.Request a, CityPlanner.Request b,
            Collection<CityPlanner.Tile> measured, Set<CityPlanner.Point> rough) {
        checkSize(a);checkSize(b);
        if(a.id().equals(b.id()))throw new IllegalArgumentException("Two distinct cities are required");
        var planned=CityPlanner.plan(seed,List.of(a,b),measured);
        if(!planned.deferred().isEmpty()||planned.cities().size()!=2)return Optional.empty();
        var first=planned.cities().stream().filter(x->x.id().equals(a.id())).findFirst().orElseThrow();
        var second=planned.cities().stream().filter(x->x.id().equals(b.id())).findFirst().orElseThrow();
        var surface=new HashMap<CityPlanner.Point,CityPlanner.Tile>();
        for(var p:measured)surface.put(p.point(),p);
        var interior=new HashSet<CityPlanner.Point>();
        for(var c:planned.cities())for(var t:c.cells())interior.add(t.point());
        var f=gate(first,second.anchor(),surface,rough,interior);
        var s=gate(second,first.anchor(),surface,rough,interior);
        return f==null||s==null?Optional.empty():Optional.of(new Plan(withGate(first,f),withGate(second,s)));
    }
    private static void checkSize(CityPlanner.Request r){
        if(r.chunkCount()<500||r.chunkCount()>600)throw new IllegalArgumentException("Commercial endpoint requires 500-600 chunks");
    }
    private static CityPlanner.City withGate(CityPlanner.City c,CityPlanner.Edge g){
        return new CityPlanner.City(c.id(),c.anchor(),c.cells(),c.enclosure(),g,c.bounds());
    }
    private static CityPlanner.Edge gate(CityPlanner.City c,CityPlanner.Point other,
            Map<CityPlanner.Point,CityPlanner.Tile> nativeTiles,Set<CityPlanner.Point> rough,Set<CityPlanner.Point> owned){
        var candidates=c.enclosure().stream().filter(e->!e.surveyRequired()).filter(e->{
            var p=e.point();var q=e.side().from(p);var r=e.side().from(q);
            if(owned.contains(q)||owned.contains(r)||rough.contains(p)||rough.contains(q)||rough.contains(r))return false;
            if(distance(q,other)>=distance(p,other))return false;
            var t=nativeTiles.get(p);var u=nativeTiles.get(q);var v=nativeTiles.get(r);
            return open(t)&&open(u)&&open(v)&&Math.abs(t.y()-u.y())<=2&&Math.abs(u.y()-v.y())<=2;
        });
        return candidates.min(Comparator.<CityPlanner.Edge>comparingLong(e->distance(e.side().from(e.point()),other))
            .thenComparingLong(e->distance(e.point(),c.anchor())).thenComparingInt(e->e.point().x())
            .thenComparingInt(e->e.point().z()).thenComparing(CityPlanner.Edge::side)).orElse(null);
    }
    private static boolean open(CityPlanner.Tile t){return t!=null&&!t.water()&&!t.wooded();}
    private static long distance(CityPlanner.Point a, CityPlanner.Point b){
        return Math.abs((long)a.x()-b.x())+Math.abs((long)a.z()-b.z());
    }
}
