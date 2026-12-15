package dev.realwalkers.city;

import java.util.*;
import dev.realwalkers.city.CityPlanner.*;

/** Deterministic surveyed chunk corridor, not surveyed block geometry or a construction permit. */
public final class IntercityRoadPlanner {
    private IntercityRoadPlanner(){}
    public enum Status { FOUND, CITY_OR_GATE_MISSING, UNSURVEYED_GATE, BLOCKED_GATE, NO_CORRIDOR, SEARCH_LIMIT }
    public record Options(int maxRise,int risePenalty,int turnPenalty,int maxExpanded){
        public Options{
            if(maxRise<0||maxRise>16||risePenalty<0||risePenalty>100
                ||turnPenalty<0||turnPenalty>100||maxExpanded<1||maxExpanded>250_000)
                throw new IllegalArgumentException("invalid road options");
        }
        public static Options gentle(){return new Options(3,8,4,80_000);}
    }
    public record Result(Status status,List<Point> path,int distanceChunks,int maxRise){
        public Result{path=List.copyOf(path);}
    }
    private record Key(Point point,Side heading){}
    private record Step(Key key,long g,long f){}
    private static Result absent(Status s){return new Result(s,List.of(),0,0);}
    public static Result route(Plan plan,String from,String to,Collection<Tile> surveyed,Set<Point> blocked,Options options){
        if(Objects.equals(from,to))return absent(Status.CITY_OR_GATE_MISSING);
        var a=plan.cities().stream().filter(c->c.id().equals(from)).findFirst().orElse(null);
        var b=plan.cities().stream().filter(c->c.id().equals(to)).findFirst().orElse(null);
        if(a==null||b==null||a.gate()==null||b.gate()==null)return absent(Status.CITY_OR_GATE_MISSING);
        if(a.gate().surveyRequired()||b.gate().surveyRequired())return absent(Status.UNSURVEYED_GATE);
        var map=new HashMap<Point,Tile>();
        for(var t:surveyed)
            if(Math.abs((long)t.x())>2_000_000||Math.abs((long)t.z())>2_000_000||Math.abs((long)t.y())>4096||map.putIfAbsent(t.point(),t)!=null)
                throw new IllegalArgumentException("invalid or duplicate surveyed tile");
        Point start=a.gate().point(),end=b.gate().point();
        Point first=a.gate().side().from(start),last=b.gate().side().from(end);
        var claimed=new HashSet<Point>(blocked);
        for(var c:plan.cities())for(var cell:c.cells())claimed.add(cell.point());
        for(var p:List.of(start,first,last,end))if(!map.containsKey(p))return absent(Status.UNSURVEYED_GATE);
        if(blocked.contains(start)||blocked.contains(end)||bad(map.get(start))||bad(map.get(end))
            ||!free(first,map,claimed)||!free(last,map,claimed)
            ||rise(map,start,first)>options.maxRise||rise(map,last,end)>options.maxRise)return absent(Status.BLOCKED_GATE);
        var initial=new Key(first,a.gate().side());
        var q=new PriorityQueue<>(Comparator.comparingLong(Step::f).thenComparingLong(Step::g)
            .thenComparingInt(v->v.key.point.x()).thenComparingInt(v->v.key.point.z())
            .thenComparingInt(v->v.key.heading.ordinal()));
        var best=new HashMap<Key,Long>();var prev=new HashMap<Key,Key>();
        best.put(initial,0L);q.add(new Step(initial,0,heuristic(first,last)));
        int steps=0;
        while(!q.isEmpty()){
            var curr=q.poll();
            if(curr.g!=best.get(curr.key))continue;
            if(++steps>options.maxExpanded)return absent(Status.SEARCH_LIMIT);
            if(curr.key.point.equals(last)){
                var path=new ArrayList<Point>();path.add(end);
                for(Key k=curr.key;k!=null;k=prev.get(k))path.add(k.point);
                path.add(start);Collections.reverse(path);
                int high=0;
                for(int i=1;i<path.size();i++)high=Math.max(high,rise(map,path.get(i-1),path.get(i)));
                return new Result(Status.FOUND,path,path.size()-1,high);
            }
            for(var side:Side.values()){
                Point p=side.from(curr.key.point);
                if(!free(p,map,claimed))continue;
                int rise=rise(map,curr.key.point,p);
                if(rise>options.maxRise)continue;
                long g=curr.g+10+(long)rise*rise*options.risePenalty
                    +(side==curr.key.heading?0:options.turnPenalty);
                var child=new Key(p,side);
                if(g>=best.getOrDefault(child,Long.MAX_VALUE))continue;
                best.put(child,g);prev.put(child,curr.key);q.add(new Step(child,g,g+heuristic(p,last)));
            }
        }
        return absent(Status.NO_CORRIDOR);
    }
    private static boolean bad(Tile t){return t.water()||t.wooded();}
    private static boolean free(Point p,Map<Point,Tile> map,Set<Point> claimed){
        var t=map.get(p);return t!=null&&!bad(t)&&!claimed.contains(p);
    }
    private static int rise(Map<Point,Tile> m,Point a,Point b){return Math.abs(m.get(a).y()-m.get(b).y());}
    private static long heuristic(Point a,Point b){return 10L*(Math.abs((long)a.x()-b.x())+Math.abs((long)a.z()-b.z()));}
}
