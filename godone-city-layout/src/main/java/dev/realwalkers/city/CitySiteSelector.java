package dev.realwalkers.city;

import java.util.*;

/** Optional placement when city centers have not been authored. Never generates terrain. */
public final class CitySiteSelector {
    private CitySiteSelector() {}
    public record Intent(String id, int chunkCount, int minimumSpacing) {
        public Intent {
            new CityPlanner.Request(id,0,0,chunkCount);
            if(minimumSpacing<1 || minimumSpacing>4096) throw new IllegalArgumentException("invalid spacing");
        }
    }
    public record Result(List<CityPlanner.Request> requests, CityPlanner.Plan plan) {
        public Result { requests=List.copyOf(requests); }
    }
    private static final Comparator<CityPlanner.Point> XY=Comparator
        .comparingInt(CityPlanner.Point::x).thenComparingInt(CityPlanner.Point::z);
    private static final int SITE_TRIES=48;

    public static Result select(long seed, Collection<Intent> intents, Collection<CityPlanner.Tile> terrain) {
        TreeMap<String, Intent> ordered=new TreeMap<>();
        for(var i:intents) if(ordered.putIfAbsent(i.id(),i)!=null) throw new IllegalArgumentException("duplicate city id");
        Map<CityPlanner.Point,CityPlanner.Tile> tiles=new HashMap<>();
        for(var t:terrain) {
            if(Math.abs((long)t.x())>2_000_000 || Math.abs((long)t.z())>2_000_000
                || Math.abs((long)t.y())>4096 || tiles.putIfAbsent(t.point(),t)!=null)
                throw new IllegalArgumentException("invalid or duplicate terrain tile");
        }
        List<CityPlanner.Request> requests=new ArrayList<>();
        List<String> deferred=new ArrayList<>();
        CityPlanner.Plan last=new CityPlanner.Plan(seed,List.of(),List.of());
        for(var intent:ordered.values()) {
            Map<CityPlanner.Point,Long> scores=new HashMap<>();
            for(var t:tiles.values()) {
                if(t.water()||t.wooded()) continue;
                if(!clearance(t.point(),intent,requests,ordered)) continue;
                long score=score(seed,intent.id(),t,tiles);
                if(score>=0) scores.put(t.point(),score);
            }
            List<CityPlanner.Point> ranked=new ArrayList<>(scores.keySet());
            ranked.sort(Comparator.<CityPlanner.Point>comparingLong(scores::get).reversed().thenComparing(XY));
            boolean found=false;
            for(int index=0;index<Math.min(SITE_TRIES,ranked.size());index++) {
                var p=ranked.get(index);
                var request=new CityPlanner.Request(intent.id(),p.x(),p.z(),intent.chunkCount());
                requests.add(request);
                var plan=CityPlanner.plan(seed,requests,tiles.values());
                if(plan.deferred().isEmpty()) {
                    last=plan; found=true; break;
                }
                requests.removeLast();
            }
            if(!found) deferred.add(intent.id());
        }
        return new Result(requests,new CityPlanner.Plan(seed,last.cities(),deferred));
    }
    private static boolean clearance(CityPlanner.Point p, Intent intent, List<CityPlanner.Request> requests,
                                     Map<String,Intent> intents) {
        for(var placed:requests) {
            long dx=(long)p.x()-placed.centerX(), dz=(long)p.z()-placed.centerZ();
            long d=Math.max(intent.minimumSpacing(),intents.get(placed.id()).minimumSpacing());
            if(dx*dx+dz*dz<d*d) return false;
        }
        return true;
    }
    private static long score(long seed,String id,CityPlanner.Tile t,Map<CityPlanner.Point,CityPlanner.Tile> terrain) {
        int build=0, water=0, forest=0, rise=0;
        for(int dx=-2;dx<=2;dx++) for(int dz=-2;dz<=2;dz++) {
            var n=terrain.get(new CityPlanner.Point(t.x()+dx,t.z()+dz));
            if(n==null) continue;
            if(n.water()) water++;
            else if(n.wooded()) forest++;
            else {
                int grade=Math.abs(n.y()-t.y());
                if(grade<=3) build++;
                rise+=grade;
            }
        }
        if(build<3) return -1; // Require a measured dry, reasonably level neighborhood.
        long hash=(seed^id.hashCode())+t.x()*0x9E3779B97F4A7C15L+t.z()*0xC2B2AE3D27D4EB4FL;
        hash=(hash^(hash>>>30))*0xBF58476D1CE4E5B9L;
        long jitter=(hash^(hash>>>27))&15;
        return Math.max(0,build*64L+Math.min(water,3)*12L+Math.min(forest,3)*9L-rise*3L)+jitter;
    }
}
