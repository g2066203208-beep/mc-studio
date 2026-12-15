package dev.realwalkers.city;

import java.util.*;

/** Defines two full-scale city territories and selects facing road exits. Does not build cities. */
public final class CommercialCityEndpoints {
    private CommercialCityEndpoints(){}
    public record Plan(CityPlanner.City first, CityPlanner.City second) {}
    /** Stable per-world, per-city draw; never rerolled merely because terrain is inconvenient. */
    public static int drawSize(long seed,String cityId,int min,int max){
        if(min<500||max>600||min>max||cityId==null||!cityId.matches("[a-z0-9_:-]{1,96}"))
            throw new IllegalArgumentException("Invalid commercial city size range or ID");
        long key=0xcbf29ce484222325L;
        for(int i=0;i<cityId.length();i++)key=(key^cityId.charAt(i))*0x100000001b3L;
        return new SplittableRandom(seed^Long.rotateLeft(key,31)).nextInt(min,max+1);
    }
    public static int requestedSize(long seed,String cityId,String spec){
        if("auto".equals(spec))return drawSize(seed,cityId,500,600);
        var r=spec.split(":",-1);
        if(r.length==2)return drawSize(seed,cityId,Integer.parseInt(r[0]),Integer.parseInt(r[1]));
        if(r.length!=1)throw new IllegalArgumentException("Expected auto, min:max, or an explicit size");
        int v=Integer.parseInt(spec);
        if(v<500||v>600)throw new IllegalArgumentException("Expected 500–600 chunks");
        return v;
    }
    public static Optional<Plan> define(long seed, CityPlanner.Request a, CityPlanner.Request b,
            Collection<CityPlanner.Tile> measured, Set<CityPlanner.Point> rough) {
        checkSize(a);checkSize(b);
        if(a.id().equals(b.id()))throw new IllegalArgumentException("Two distinct cities are required");
        var surface=new HashMap<CityPlanner.Point,CityPlanner.Tile>();
        for(var p:measured)surface.put(p.point(),p);
        var plots=measured.stream().filter(t->!t.water()).toList();
        var trial=CityPlanner.plan(seed,List.of(a,b),plots);
        var initial=pair(trial,a,b,surface,rough);
        if(initial.isPresent())return initial;
        for(var aa:shifts(a,surface))for(var bb:shifts(b,surface)){
            var result=pair(CityPlanner.plan(seed,List.of(aa,bb),plots),a,b,surface,rough);
            if(result.isPresent())return result;
        }
        return Optional.empty();
    }
    private static List<CityPlanner.Request> shifts(CityPlanner.Request r,Map<CityPlanner.Point,CityPlanner.Tile> s){
        record Rank(int x,int z,int dry,int dist) {}
        var alternatives=new ArrayList<Rank>();
        for(int dx=-12;dx<=12;dx+=4)for(int dz=-12;dz<=12;dz+=4){
            int x=r.centerX()+dx,z=r.centerZ()+dz;
            if(!open(s.get(new CityPlanner.Point(x,z))))continue;
            int land=0;
            for(int u=-8;u<=8;u++)for(int v=-8;v<=8;v++){
                var t=s.get(new CityPlanner.Point(x+u,z+v));
                if(t!=null&&!t.water())land++;
            }
            alternatives.add(new Rank(x,z,land,Math.abs(dx)+Math.abs(dz)));
        }
        return alternatives.stream().sorted(Comparator.comparingInt(Rank::dry).reversed()
            .thenComparingInt(Rank::dist).thenComparingInt(Rank::x).thenComparingInt(Rank::z)).limit(5)
            .map(p->new CityPlanner.Request(r.id(),p.x(),p.z(),r.chunkCount())).toList();
    }
    private static Optional<Plan> pair(CityPlanner.Plan planned, CityPlanner.Request a,CityPlanner.Request b,
            Map<CityPlanner.Point,CityPlanner.Tile> surface,Set<CityPlanner.Point> rough){
        if(!planned.deferred().isEmpty()||planned.cities().size()!=2)return Optional.empty();
        var first=planned.cities().stream().filter(x->x.id().equals(a.id())).findFirst().orElseThrow();
        var second=planned.cities().stream().filter(x->x.id().equals(b.id())).findFirst().orElseThrow();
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

            var t=nativeTiles.get(p);var u=nativeTiles.get(q);var v=nativeTiles.get(r);
            return open(t)&&open(u)&&open(v)&&Math.abs(t.y()-u.y())<=2&&Math.abs(u.y()-v.y())<=2;
        });
        return candidates.min(Comparator.<CityPlanner.Edge>comparingLong(e->distance(e.side().from(e.point()),other) + (distance(e.side().from(e.point()),other)<distance(e.point(),other)?0:48))
            .thenComparingLong(e->distance(e.point(),c.anchor())).thenComparingInt(e->e.point().x())
            .thenComparingInt(e->e.point().z()).thenComparing(CityPlanner.Edge::side)).orElse(null);
    }
    private static boolean open(CityPlanner.Tile t){return t!=null&&!t.water()&&!t.wooded();}
    private static long distance(CityPlanner.Point a, CityPlanner.Point b){
        return Math.abs((long)a.x()-b.x())+Math.abs((long)a.z()-b.z());
    }
}
