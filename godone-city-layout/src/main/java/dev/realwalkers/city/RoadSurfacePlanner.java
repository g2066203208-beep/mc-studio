package dev.realwalkers.city;

import java.util.*;

/** Block-resolution verification inside a chosen surveyed corridor: never treats a mixed chunk as all dry. */
public final class RoadSurfacePlanner {
    private RoadSurfacePlanner(){}
    public record Point(int x,int z){}
    public record Terrain(int y,boolean dryAndUnobstructed){}
    public record Step(Point point,int y){}
    private record Key(Point p,int dir){}
    private record Node(Key key,long score,long estimate){}
    private static final int[][] DIR={{1,0},{0,1},{-1,0},{0,-1}};
    public static Optional<List<Step>> route(Point start,Point end,Map<Point,Terrain> surface,
                       Set<CityPlanner.Point> corridor,int width,int maxExpanded){
        if(width<1||width>7||(width&1)==0||maxExpanded<1)throw new IllegalArgumentException("invalid road-width budget");
        var radius=(width-1)/2;
        var cache=new HashMap<Point,Boolean>();
        if(!allowed(start,surface,corridor,radius,cache)||!allowed(end,surface,corridor,radius,cache))return Optional.empty();
        Comparator<Node> order=Comparator.comparingLong(Node::estimate).thenComparingLong(Node::score)
            .thenComparingInt(v->v.key().p().x()).thenComparingInt(v->v.key().p().z()).thenComparingInt(v->v.key().dir());
        var queue=new PriorityQueue<Node>(order);var best=new HashMap<Key,Long>();var prev=new HashMap<Key,Key>();
        var initial=new Key(start,-1);
        best.put(initial,0L);queue.add(new Node(initial,0,dist(start,end)*10L));
        int expanded=0;
        while(!queue.isEmpty()&&expanded<maxExpanded){
            var now=queue.remove();var k=now.key();var p=k.p();
            if(best.getOrDefault(k,Long.MAX_VALUE)!=now.score())continue;
            expanded++;
            if(p.equals(end)){
                var result=new ArrayList<Step>();
                for(Key q=k;q!=null;q=prev.get(q))result.add(new Step(q.p(),surface.get(q.p()).y()));
                Collections.reverse(result);
                return Optional.of(List.copyOf(result));
            }
            for(int heading=0;heading<DIR.length;heading++){
                var off=DIR[heading];var n=new Point(p.x()+off[0],p.z()+off[1]);
                if(!allowed(n,surface,corridor,radius,cache))continue;
                int rise=Math.abs(surface.get(p).y()-surface.get(n).y());
                if(rise>1)continue;
                long g=now.score()+10+rise*22L+(heading==k.dir()||k.dir()<0?0:5);
                var next=new Key(n,heading);
                if(g>=best.getOrDefault(next,Long.MAX_VALUE))continue;
                best.put(next,g);prev.put(next,k);
                queue.add(new Node(next,g,g+dist(n,end)*10L));
            }
        }
        return Optional.empty();
    }
    private static boolean allowed(Point p,Map<Point,Terrain> m,Set<CityPlanner.Point> corridor,int radius,
                                   Map<Point,Boolean> cache) {
        return cache.computeIfAbsent(p,k->{
            var t=m.get(k);
            if(t==null||!t.dryAndUnobstructed()||!corridor.contains(new CityPlanner.Point(Math.floorDiv(k.x(),16),Math.floorDiv(k.z(),16))))return false;
            for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++){
                var n=m.get(new Point(k.x()+dx,k.z()+dz));
                if(n==null||!n.dryAndUnobstructed()||Math.abs(t.y()-n.y())>1)return false;
            }
            return true;
        });
    }
    private static long dist(Point a,Point b){return Math.abs((long)a.x()-b.x())+Math.abs((long)a.z()-b.z());}
}
