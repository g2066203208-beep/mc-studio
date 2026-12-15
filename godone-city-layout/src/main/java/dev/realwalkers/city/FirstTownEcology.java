package dev.realwalkers.city;

import java.util.*;

/** Ranks real blocks for a first-town ecological layout; never writes or flattens terrain. */
public final class FirstTownEcology {
    private FirstTownEcology() {}
    public enum Ground { OPEN, WOOD, WATER, UNKNOWN }
    public enum Zone { CORE, HOMES, FARM, PASTURE, WOOD_RESERVE, WATER_RESERVE }
    public record GroundTile(CityPlanner.Point point,int medianY,int spread,Ground ground) {}
    public record Parish(CityPlanner.Point core,Map<CityPlanner.Point,Zone> zones,int requiredChunks,boolean completeFootprint) {
        public Parish{zones=Map.copyOf(zones);}
    }

    public static Optional<Parish> plan(Collection<GroundTile> known,int target){
        if(target<1||target>1024)throw new IllegalArgumentException("Invalid footprint");
        var map=new HashMap<CityPlanner.Point,GroundTile>();
        for(var c:known)if(map.putIfAbsent(c.point(),c)!=null)throw new IllegalArgumentException("Duplicate terrain");
        var water=known.stream().filter(t->t.ground()==Ground.WATER).map(GroundTile::point).toList();
        var wood=known.stream().filter(t->t.ground()==Ground.WOOD).map(GroundTile::point).toList();
        var order=Comparator.comparingInt(CityPlanner.Point::x).thenComparingInt(CityPlanner.Point::z);
        var safe=known.stream().filter(t->t.ground()==Ground.OPEN&&t.spread()<=5
            &&water.stream().noneMatch(w->d(t.point(),w)<=1)).toList();
        var core=safe.stream().min(Comparator.<GroundTile>comparingLong(t->{
            long count=safe.stream().filter(x->d(t.point(),x.point())<=2&&Math.abs(t.medianY()-x.medianY())<=2).count();
            return 8*Math.min(tele(t.point(),water),20)+Math.min(tele(t.point(),wood),20)-count*24+t.spread()*5L;
        }).thenComparing(GroundTile::point,order)).orElse(null);
        if(core==null)return Optional.empty();
        var seen=new HashSet<CityPlanner.Point>();
        var zones=new LinkedHashMap<CityPlanner.Point,Zone>();
        var queue=new PriorityQueue<CityPlanner.Point>(Comparator.<CityPlanner.Point>comparingLong(p->{
            var c=map.get(p);
            return d(p,core.point())*10+Math.abs((long)c.medianY()-core.medianY())+c.spread()*2L;
        }).thenComparing(order));
        queue.add(core.point());seen.add(core.point());
        var open=new ArrayList<GroundTile>();
        while(!queue.isEmpty()&&zones.size()<target){
            var p=queue.remove();var t=map.get(p);
            var zone=switch(t.ground()){
                case WATER->Zone.WATER_RESERVE;
                case WOOD->Zone.WOOD_RESERVE;
                case OPEN->d(p,core.point())<=1&&t.spread()<=5?Zone.CORE
                    :t.spread()<=5&&tele(p,water)<=3&&tele(p,water)>=1?Zone.FARM
                    :d(p,core.point())<=5&&t.spread()<=5?Zone.HOMES:Zone.PASTURE;
                default->throw new IllegalStateException("Unsurveyed land admitted");
            };
            zones.put(p,zone);
            if(t.ground()==Ground.OPEN)open.add(t);
            for(var dir:CityPlanner.Side.values()){
                var q=dir.from(p);var neighbor=map.get(q);
                if(neighbor!=null&&neighbor.ground()!=Ground.UNKNOWN&&seen.add(q))queue.add(q);
            }
        }
        // Full-sized label requires a majority of usable land and both reserve types.
        boolean complete=zones.size()==target&&open.size()*2>=target
            &&zones.containsValue(Zone.WATER_RESERVE)&&zones.containsValue(Zone.WOOD_RESERVE);
        return Optional.of(new Parish(core.point(),zones,target,complete));
    }
    private static long tele(CityPlanner.Point p,List<CityPlanner.Point> region){
        return region.stream().mapToLong(q->d(p,q)).min().orElse(99);
    }
    private static long d(CityPlanner.Point a,CityPlanner.Point b){
        return Math.abs((long)a.x()-b.x())+Math.abs((long)a.z()-b.z());
    }
}
