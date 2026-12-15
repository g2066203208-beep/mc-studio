package dev.realwalkers.city;

import java.util.*;

/** Proposes a new, route-connected settlement without regenerating any established city. */
public final class CityExpansionPlanner {
    private CityExpansionPlanner(){}
    public record Road(List<CityPlanner.Point> chunks,long cost,int maxRise){
        public Road {
            chunks=List.copyOf(chunks);
            if(chunks.size()<2||cost<0||maxRise<0)throw new IllegalArgumentException("invalid road score");
        }
    }
    @FunctionalInterface public interface RoadCheck {
        Optional<Road> route(CityPlanner.Plan plan,String from,String to,Collection<CityPlanner.Tile> surveyed);
    }
    public record Expansion(CityPlanner.Plan plan,Optional<Road> road,String status,int sitesTried,int gatesTried){}
    private static final Comparator<CityPlanner.Point> POINT=Comparator.comparingInt(CityPlanner.Point::x).thenComparingInt(CityPlanner.Point::z);
    private static int distance(CityPlanner.Point a,CityPlanner.Point b){
        return Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z());
    }
    public static Expansion append(CityPlanner.Plan current,String originId,CitySiteSelector.Intent intent,
                     Collection<CityPlanner.Tile> surveyed,Set<CityPlanner.Point> reserved,RoadCheck roadCheck){
        Objects.requireNonNull(roadCheck);
        if(!current.deferred().isEmpty())throw new IllegalArgumentException("existing plan is incomplete");
        var origin=current.cities().stream().filter(c->c.id().equals(originId)).findFirst().orElseThrow();
        if(current.cities().stream().anyMatch(c->c.id().equals(intent.id())))throw new IllegalArgumentException("duplicate city id");
        var surface=new HashMap<CityPlanner.Point,CityPlanner.Tile>();
        for(var tile:surveyed)if(surface.putIfAbsent(tile.point(),tile)!=null)throw new IllegalArgumentException("duplicate terrain cell");
        var excluded=new HashSet<>(reserved);
        for(var c:current.cities()){
            for(var p:c.cells()){
                excluded.add(p.point());
                for(var d:CityPlanner.Side.values())excluded.add(d.from(p.point()));
            }
            excluded.add(c.gate().side().from(c.gate().point()));
        }
        var permitted=surface.values().stream().filter(t->!excluded.contains(t.point())).toList();
        var ranked=new ArrayList<CityPlanner.Tile>();
        var suitability=new HashMap<CityPlanner.Point,Integer>();
        for(var t:permitted){
            if(t.water()||t.wooded())continue;
            long dx=(long)t.x()-origin.anchor().x(),dz=(long)t.z()-origin.anchor().z();
            long sep=intent.minimumSpacing();
            if(dx*dx+dz*dz<sep*sep)continue;
            int build=0,rough=0;
            for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
                var n=surface.get(new CityPlanner.Point(t.x()+x,t.z()+z));
                if(n==null||n.water()||n.wooded()||excluded.contains(n.point()))continue;
                int diff=Math.abs(n.y()-t.y());
                if(diff<=3)build++;
                rough+=Math.min(10,diff);
            }
            if(build<Math.max(4,Math.min(intent.chunkCount(),9)))continue;
            suitability.put(t.point(),build*25-rough*2);
            ranked.add(t);
        }
        ranked.sort(Comparator.<CityPlanner.Tile>comparingInt(t->suitability.get(t.point())).reversed()
                    .thenComparing(CityPlanner.Tile::point,POINT));
        long bestScore=Long.MAX_VALUE;
        CityPlanner.Plan selected=current;
        Optional<Road> best=Optional.empty();
        int sites=0,gates=0;
        for(var v:ranked){
            if(sites++>=32){sites=32;break;}
            var result=CityPlanner.plan(current.seed(),List.of(new CityPlanner.Request(intent.id(),v.x(),v.z(),intent.chunkCount())),permitted);
            if(result.cities().size()!=1||!result.deferred().isEmpty())continue;
            var successor=result.cities().getFirst();
            long dx=(long)successor.anchor().x()-origin.anchor().x(),dz=(long)successor.anchor().z()-origin.anchor().z();
            long sep=intent.minimumSpacing();
            if(dx*dx+dz*dz<sep*sep)continue;
            List<CityPlanner.Edge> usable=successor.enclosure().stream().filter(e->!e.surveyRequired())
                .sorted(Comparator.<CityPlanner.Edge>comparingInt(e->distance(e.side().from(e.point()),origin.gate().side().from(origin.gate().point())))
                .thenComparing(CityPlanner.Edge::point,POINT).thenComparing(CityPlanner.Edge::side)).limit(8).toList();
            for(var gate:usable){
                var newCity=new CityPlanner.City(successor.id(),successor.anchor(),successor.cells(),successor.enclosure(),gate,successor.bounds());
                var all=new ArrayList<>(current.cities());all.add(newCity);
                var proposed=new CityPlanner.Plan(current.seed(),all,List.of());
                gates++;
                var routing=roadCheck.route(proposed,originId,intent.id(),surveyed);
                if(routing.isEmpty())continue;
                var path=routing.get();
                // Do not accept a partial route, sideways arrival, duplicated cells, or jumps.
                if(!usablePath(path,origin.gate(),gate))continue;
                long score=path.cost()*3L+path.maxRise()*30L-suitability.get(v.point());
                if(score<bestScore){bestScore=score;best=routing;selected=proposed;}
            }
        }
        return new Expansion(selected,best,best.isPresent()?"READY":sites==0?"NO_SURVEYED_SITE":"NO_SAFE_ROAD",sites,gates);
    }
    private static boolean usablePath(Road road, CityPlanner.Edge head, CityPlanner.Edge tail){
        var p=road.chunks();
        if(p.size()<3||!p.getFirst().equals(head.point())||!p.getLast().equals(tail.point())
           ||!p.get(1).equals(head.side().from(head.point()))||!p.get(p.size()-2).equals(tail.side().from(tail.point()))
           ||new HashSet<>(p).size()!=p.size())return false;
        for(int i=1;i<p.size();i++)if(distance(p.get(i),p.get(i-1))!=1)return false;
        return true;
    }
}
