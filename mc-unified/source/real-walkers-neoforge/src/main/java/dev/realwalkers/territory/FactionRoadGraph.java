package dev.realwalkers.territory;

import java.util.*;

/** A deterministic, bidirectional, corner-safe road network over actual saved claims. */
public final class FactionRoadGraph {
    public static final int HALF_WIDTH=5;
    public static final int SHOULDER_WIDTH=2;
    public static final int OUTER_HALF_WIDTH=HALF_WIDTH+SHOULDER_WIDTH;
    public record Point(int x,int z) {}
    public record Link(String from,String to,List<Point> points,int length) {
        public Link {points=List.copyOf(points);}
        public String other(String end){return end.equals(from)?to:from;}
    }
    private final List<Link> links;
    private final Map<String,List<Link>> adjacent;
    private FactionRoadGraph(List<Link> links,List<TerritoryHundredPlan.Claim> claims){
        this.links=List.copyOf(links);
        var m=new TreeMap<String,List<Link>>();
        for(var c:claims)m.put(c.id(),new ArrayList<>());
        for(var l:links){m.get(l.from()).add(l);m.get(l.to()).add(l);}
        m.replaceAll((k,v)->List.copyOf(v));
        adjacent=Map.copyOf(m);
    }
    public List<Link> links(){return links;}
    public static FactionRoadGraph build(List<TerritoryHundredPlan.Claim> input){
        var claims=input.stream().sorted(Comparator.comparingInt(TerritoryHundredPlan.Claim::banner)).toList();
        if(claims.size()<2||claims.size()>100||claims.stream().map(TerritoryHundredPlan.Claim::id).distinct().count()!=claims.size())
            throw new IllegalArgumentException("invalid road claims");
        var candidates=new ArrayList<Link>();
        for(int i=0;i<claims.size();i++)for(int j=i+1;j<claims.size();j++){
            var a=claims.get(i);var b=claims.get(j);
            int dx=b.centerX()-a.centerX(),dz=b.centerZ()-a.centerZ();
            if(Math.abs(dx)>1400||Math.abs(dz)>1400)continue;
            var p=new Point(a.centerX(),a.centerZ());var q=new Point(b.centerX(),b.centerZ());
            // Leave each town along a gate approach; put the offset between the towns where possible.
            var horizontal=List.of(p,new Point(p.x()+dx/2,p.z()),new Point(p.x()+dx/2,q.z()),q);
            var vertical=List.of(p,new Point(p.x(),p.z()+dz/2),new Point(q.x(),p.z()+dz/2),q);
            boolean horizontalFirst=Math.abs(dx)>=Math.abs(dz);
            for(var raw:List.of(horizontalFirst?horizontal:vertical,horizontalFirst?vertical:horizontal)){
                List<Point> points=raw.stream().distinct().toList();
                if(clear(points,a,b,claims)){candidates.add(new Link(a.id(),b.id(),points,Math.abs(dx)+Math.abs(dz)));break;}
            }
        }
        candidates.sort(Comparator.comparingInt(Link::length).thenComparing(Link::from).thenComparing(Link::to));
        var parent=new HashMap<String,String>();var degree=new HashMap<String,Integer>();var chosen=new ArrayList<Link>();
        for(var c:claims){parent.put(c.id(),c.id());degree.put(c.id(),0);}
        for(var e:candidates){
            String a=root(parent,e.from()),b=root(parent,e.to());if(a.equals(b))continue;
            parent.put(a,b);add(chosen,degree,e);
            if(chosen.size()==claims.size()-1)break;
        }
        if(chosen.size()!=claims.size()-1)throw new IllegalStateException("cannot connect every faction without crossing another claim");
        var selected=new HashSet<>(chosen);
        for(var e:candidates){
            if(chosen.size()>=claims.size()-1+Math.min(20,claims.size()/4))break;
            if(!selected.contains(e)&&e.length()<850&&degree.get(e.from())<4&&degree.get(e.to())<4)add(chosen,degree,e);
        }
        return new FactionRoadGraph(chosen,claims);
    }
    private static void add(List<Link> chosen,Map<String,Integer> degrees,Link e){
        chosen.add(e);degrees.merge(e.from(),1,Integer::sum);degrees.merge(e.to(),1,Integer::sum);
    }
    private static String root(Map<String,String> m,String a){while(!a.equals(m.get(a)))a=m.get(a);return a;}
    private static boolean clear(List<Point> points,TerritoryHundredPlan.Claim a,TerritoryHundredPlan.Claim b,List<TerritoryHundredPlan.Claim> claims){
        for(var c:claims){
            if(c==a||c==b)continue;
            int x0=c.minX()*16,z0=c.minZ()*16,x1=(c.maxX()+1)*16-1,z1=(c.maxZ()+1)*16-1;
            for(int i=1;i<points.size();i++){
                Point p=points.get(i-1),q=points.get(i);
                if(Math.min(p.x,q.x)-OUTER_HALF_WIDTH<=x1&&Math.max(p.x,q.x)+OUTER_HALF_WIDTH>=x0&&
                   Math.min(p.z,q.z)-OUTER_HALF_WIDTH<=z1&&Math.max(p.z,q.z)+OUTER_HALF_WIDTH>=z0)return false;
            }
        }
        return true;
    }
    private record Visit(String id,int distance) {}
    /** Least-distance route, including intermediate factions; empty means no route. */
    public List<String> route(String from,String to){
        if(!adjacent.containsKey(from)||!adjacent.containsKey(to))return List.of();
        var distance=new HashMap<String,Integer>();var prev=new HashMap<String,String>();
        var queue=new PriorityQueue<Visit>(Comparator.comparingInt(Visit::distance).thenComparing(Visit::id));
        distance.put(from,0);queue.add(new Visit(from,0));
        while(!queue.isEmpty()){
            var v=queue.remove();if(v.distance!=distance.get(v.id))continue;
            if(v.id.equals(to)){
                var path=new ArrayList<String>();for(String p=to;p!=null;p=prev.get(p))path.add(p);
                Collections.reverse(path);return List.copyOf(path);
            }
            for(var l:adjacent.get(v.id)){
                String n=l.other(v.id);int d=v.distance+l.length();
                if(d<distance.getOrDefault(n,Integer.MAX_VALUE)){distance.put(n,d);prev.put(n,v.id);queue.add(new Visit(n,d));}
            }
        }
        return List.of();
    }
}
