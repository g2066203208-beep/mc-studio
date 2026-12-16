package dev.realwalkers.territory;

import java.util.*;

/** Terrain-independent carriage clearance, including swept turning squares. No building edits. */
public final class CapitalCarriageRoutes {
    private CapitalCarriageRoutes(){}
    public record Point(int x,int z){}
    public record Gate(String id, Point stop, int inward) {
        public Gate { if(id==null||id.isBlank()||stop==null||inward<0||inward>3)throw new IllegalArgumentException("gate"); }
    }
    public record Track(List<Point> centers,Set<Point> paving) {
        public Track { centers=List.copyOf(centers);paving=Set.copyOf(paving); }
    }
    public record Join(String from,String to,Track route){}
    public record Plan(List<Join> joins,List<String> blocked) {
        public Plan { joins=List.copyOf(joins);blocked=List.copyOf(blocked); }
        public boolean fullNetwork(){return blocked.isEmpty()&&!joins.isEmpty();}
    }
    @FunctionalInterface public interface Ground {
        /** 0 means blocked/unknown/protected; 1 for existing carriage surface; higher for convertible land. */
        int price(int x,int z);
    }
    private static final int[] DX={1,0,-1,0},DZ={0,1,0,-1};
    private record Node(int x,int z,int dir){}
    private record Visit(Node node,int distance,int priority){}
    private record Step(Node previous,int distance){}
    private static Point point(Node n){return new Point(n.x,n.z);}
    /** Links each gate to a common assembly point. Entries without verified swept clearance stay blocked. */
    public static Plan network(Collection<Gate> entrances,Point market,Ground ground,int straight,int turn){
        if(straight<1||turn<straight||turn>12)throw new IllegalArgumentException("carriage envelope");
        Objects.requireNonNull(ground);Objects.requireNonNull(market);
        var links=new ArrayList<Join>();var blocked=new ArrayList<String>();var ids=new HashSet<String>();
        // Same physical corridor is returned in both directions by reversing its centers.
        for(var gate:entrances){
            if(!ids.add(gate.id))throw new IllegalArgumentException("duplicate gate");
            var track=find(gate,market,ground,straight,turn);
            if(track.isPresent())links.add(new Join(gate.id,"market",track.get()));
            else blocked.add(gate.id);
        }
        return new Plan(links,blocked);
    }
    private static Optional<Track> find(Gate gate,Point end,Ground ground,int half,int turn){
        var origin=new Node(gate.stop.x,gate.stop.z,gate.inward);
        if(square(ground,origin.x,origin.z,half)==0||square(ground,end.x,end.z,turn)==0)return Optional.empty();
        var steps=new HashMap<Node,Step>();
        var open=new PriorityQueue<Visit>(Comparator.comparingInt(Visit::priority).thenComparingInt(v->v.node.x)
            .thenComparingInt(v->v.node.z).thenComparingInt(v->v.node.dir));
        var caches=new HashMap<Point,Integer>();
        var turning=new HashMap<Point,Boolean>();
        steps.put(origin,new Step(null,0));open.add(new Visit(origin,0,0));
        while(!open.isEmpty()){
            var curr=open.remove();var n=curr.node;var here=point(n);
            if(steps.get(n).distance!=curr.distance)continue;
            if(here.equals(end))return Optional.of(reconstruct(n,steps,half,turn));
            for(int i=0;i<4;i++){
                if(i==(n.dir+2)%4||(n.equals(origin)&&i!=n.dir))continue;
                boolean bends=i!=n.dir;
                if(bends&&!turning.computeIfAbsent(here,p->square(ground,p.x,p.z,turn)!=0))continue;
                var next=new Node(n.x+DX[i],n.z+DZ[i],i);var dest=point(next);
                int price=caches.computeIfAbsent(dest,p->square(ground,p.x,p.z,half));
                if(price==0)continue;
                int dist=curr.distance+10+price+(bends?60:0);
                if(steps.containsKey(next)&&steps.get(next).distance<=dist)continue;
                steps.put(next,new Step(n,dist));
                int h=(Math.abs(end.x-next.x)+Math.abs(end.z-next.z))*10;
                open.add(new Visit(next,dist,dist+h));
            }
        }
        return Optional.empty();
    }
    private static int square(Ground g,int x,int z,int r){
        int sum=0;for(int a=-r;a<=r;a++)for(int b=-r;b<=r;b++){
            int p=g.price(x+a,z+b);if(p<=0)return 0;sum+=Math.min(p,100);
        }
        return (sum+(2*r+1)*(2*r+1)-1)/((2*r+1)*(2*r+1));
    }
    private static Track reconstruct(Node stop,Map<Node,Step> steps,int straight,int turns){
        var out=new ArrayList<Point>();var paved=new HashSet<Point>();var last=stop;
        fill(paved,point(stop),turns);
        for(Node at=stop;at!=null;at=steps.get(at).previous){
            var p=point(at);out.add(p);fill(paved,p,at.dir==last.dir?straight:turns);last=at;
        }
        Collections.reverse(out);return new Track(out,paved);
    }
    private static void fill(Set<Point> out,Point c,int r){
        for(int x=-r;x<=r;x++)for(int z=-r;z<=r;z++)out.add(new Point(c.x+x,c.z+z));
    }
}
