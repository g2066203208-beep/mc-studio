package dev.realwalkers.city;

import java.util.*;
import java.util.function.Function;

/** Budgeted continent-scale search. Output is scouting waypoints, never a construction alignment. */
public final class CommercialCorridor {
    private CommercialCorridor() {}
    public enum State { FOUND, NO_DRY_CORRIDOR, BUDGET }
    public record Result(State state,List<CityPlanner.Point> points,int probed){
        public Result{points=List.copyOf(points);}
    }
    public record Sample(int surfaceY,boolean water,boolean woods){}
    private record Node(CityPlanner.Point p,long g,long score) {}
    private static final int[][] DIRS={{1,0},{0,1},{-1,0},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};

    public static Result scout(CityPlanner.Point first,CityPlanner.Point last,int width,int limit,
                              Function<CityPlanner.Point,Sample> source){
        if(width<8||width>192||limit<32||limit>50_000)throw new IllegalArgumentException("invalid reconnaissance bounds");
        final int stride=8;
        var a=round(first,stride);var b=round(last,stride);
        int left=Math.min(a.x(),b.x())-width,right=Math.max(a.x(),b.x())+width;
        int top=Math.min(a.z(),b.z())-width,bottom=Math.max(a.z(),b.z())+width;
        var samples=new HashMap<CityPlanner.Point,Optional<Sample>>();
        Function<CityPlanner.Point,Sample> grab=p->{
            if(!samples.containsKey(p)&&samples.size()>=limit)return null;
            return samples.computeIfAbsent(p,x->Optional.ofNullable(source.apply(x))).orElse(null);
        };
        Comparator<Node> priority=Comparator.comparingLong(Node::score).thenComparingLong(Node::g)
            .thenComparingInt(n->n.p().x()).thenComparingInt(n->n.p().z());
        var queue=new PriorityQueue<Node>(priority);
        var prev=new HashMap<CityPlanner.Point,CityPlanner.Point>();var best=new HashMap<CityPlanner.Point,Long>();
        // The first/last lattice cells are tied to their real exits by an intermediate sample.
        // If a gate rounds into water, a neighboring lattice cell may be used instead.
        var goal=new HashSet<CityPlanner.Point>();
        for(int dx=-stride;dx<=stride;dx+=stride)for(int dz=-stride;dz<=stride;dz+=stride){
            var begin=new CityPlanner.Point(a.x()+dx,a.z()+dz);
            var end=new CityPlanner.Point(b.x()+dx,b.z()+dz);
            if(passable(grab.apply(begin))&&passable(grab.apply(mid(first,begin)))){
                long g=flat(first,begin);best.put(begin,g);queue.add(new Node(begin,g,g+flat(begin,last)));
            }
            if(passable(grab.apply(end))&&passable(grab.apply(mid(last,end))))goal.add(end);
        }
        while(!queue.isEmpty()){
            var n=queue.remove();var p=n.p();
            if(n.g()!=best.getOrDefault(p,Long.MAX_VALUE))continue;
            if(goal.contains(p)){
                var path=new ArrayList<CityPlanner.Point>();
                for(var q=p;q!=null;q=prev.get(q))path.add(q);
                Collections.reverse(path);
                if(!path.getFirst().equals(first))path.addFirst(first);
                if(!path.getLast().equals(last))path.addLast(last);
                return new Result(State.FOUND,path,samples.size());
            }
            if(samples.size()>=limit)break;
            var origin=grab.apply(p);
            for(var d:DIRS){
                var q=new CityPlanner.Point(p.x()+d[0]*stride,p.z()+d[1]*stride);
                if(q.x()<left||q.x()>right||q.z()<top||q.z()>bottom)continue;
                var u=grab.apply(q);var m=grab.apply(mid(p,q));
                if(!passable(u)||!passable(m))continue;
                int rise1=Math.abs(origin.surfaceY()-m.surfaceY()),rise2=Math.abs(u.surfaceY()-m.surfaceY());
                if(rise1>16||rise2>16)continue;
                long g=n.g()+flat(p,q)+18L*(rise1+rise2)+(m.woods()||u.woods()?160:0);
                if(g>=best.getOrDefault(q,Long.MAX_VALUE))continue;
                best.put(q,g);prev.put(q,p);queue.add(new Node(q,g,g+flat(q,last)));
            }
        }
        return new Result(samples.size()>=limit?State.BUDGET:State.NO_DRY_CORRIDOR,List.of(),samples.size());
    }
    private static boolean passable(Sample q){return q!=null&&!q.water();}
    private static CityPlanner.Point round(CityPlanner.Point p,int step){
        return new CityPlanner.Point(Math.floorDiv(p.x()+step/2,step)*step,Math.floorDiv(p.z()+step/2,step)*step);
    }
    private static CityPlanner.Point mid(CityPlanner.Point a,CityPlanner.Point b){
        return new CityPlanner.Point(a.x()+(b.x()-a.x())/2,a.z()+(b.z()-a.z())/2);
    }
    private static long flat(CityPlanner.Point a,CityPlanner.Point b){
        return Math.round(Math.hypot((long)a.x()-b.x(),(long)a.z()-b.z())*10);
    }
}
