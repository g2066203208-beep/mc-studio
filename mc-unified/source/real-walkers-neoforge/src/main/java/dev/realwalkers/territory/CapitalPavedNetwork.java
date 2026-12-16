package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** One surface per connected street, rasterized in world blocks instead of merging independent chunk squares. */
public final class CapitalPavedNetwork {
    private CapitalPavedNetwork(){}
    public enum Surface { BRICK, SETTS, CURB }
    public record P(int x,int z){P step(Side s){return new P(x+s.dx,z+s.dz);} Cell chunk(){return new Cell(x>>4,z>>4);}}
    public record Access(P porch,Side facing){}
    public record Paving(Map<P,Surface> ground,Set<Cell> arterials,Set<P> connections){}
    private record Line(P a,P b,double from,double to,Surface ground){}
    private static P center(Cell c){return new P(c.x()*16+8,c.z()*16+8);}
    public static Paving make(Plan plan,Cell plaza,Collection<Access> doors,Set<Cell> arterialDestinations){
        var roads=plan.roads();
        var reds=new TreeSet<Cell>();plan.gatePaths().values().forEach(reds::addAll);reds.add(plaza);
        for(var dest:arterialDestinations)reds.addAll(link(roads,dest,reds));
        var lines=new ArrayList<Line>();var seam=new LinkedHashSet<P>();
        for(var r:roads.values()){
            var p=center(r.cell());
            for(var side:r.joins()){
                var next=r.cell().move(side);
                if(r.cell().compareTo(next)>0)continue;
                var b=center(next);
                // Vary width on the approach to a junction, not on the district boundary.
                if(reds.contains(r.cell())&&reds.contains(next))lines.add(new Line(p,b,4.30,4.30,Surface.BRICK));
                else{
                    var mid=new P((p.x+b.x)/2,(p.z+b.z)/2);
                    lines.add(new Line(p,mid,2.35,2.35,Surface.SETTS));lines.add(new Line(mid,b,2.35,2.35,Surface.SETTS));
                }
                seam.add(new P((p.x+b.x)/2,(p.z+b.z)/2));
            }
        }
        for(var d:doors){
            var e=d.porch.step(d.facing);
            var road=roads.get(e.chunk());if(road==null)throw new IllegalArgumentException("Entrance does not meet its street: "+e);
            var c=center(road.cell());
            var h=d.facing==Side.NORTH||d.facing==Side.SOUTH?new P(e.x,c.z):new P(c.x,e.z);
            // The last few blocks to the front door are a footpath, not a new carriageway.
            lines.add(new Line(e,h,1.18,1.18,Surface.SETTS));
            lines.add(new Line(h,c,1.18,1.18,Surface.SETTS));
            seam.add(e);
        }
        var result=new HashMap<P,Surface>();
        for(var s:lines)stamp(s,roads.keySet(),result);
        // A small intentional civic court, flush and joined to the arterial network.
        var center=center(plaza);
        for(int dx=-11;dx<=11;dx++)for(int dz=-9;dz<=9;dz++)
            if(Math.abs(dx)+Math.abs(dz)<=17){
                var p=new P(center.x+dx,center.z+dz);
                if(roads.containsKey(p.chunk()))color(result,p,Surface.BRICK);
            }
        // Never leave an isolated spot of unpaved ground inside a visible junction.
        boolean changed=true;int passes=0;
        while(changed&&passes++<4){changed=false;
            var fill=new HashMap<P,Surface>();
            for(P p:result.keySet())for(var d:Side.values()){
                var q=p.step(d);if(result.containsKey(q)||!roads.containsKey(q.chunk()))continue;
                int paths=0,red=0;for(var s:Side.values()){var color=result.get(q.step(s));if(color!=null)paths++;if(color==Surface.BRICK)red++;}
                if(paths>=3)fill.put(q,red>=2?Surface.BRICK:Surface.SETTS);
            }
            if(!fill.isEmpty()){result.putAll(fill);changed=true;}
        }
        // Flush curbs belong to the outside of the completed ribbon, not to chunk edges.
        var edge=new HashSet<P>();
        for(P p:result.keySet())if(result.get(p)==Surface.BRICK)
            for(var d:Side.values()){
                P q=p.step(d);
                if(!result.containsKey(q)&&roads.containsKey(q.chunk()))edge.add(q);
            }
        for(P p:edge)result.putIfAbsent(p,Surface.CURB);
        for(var p:seam)if(!result.containsKey(p))throw new IllegalStateException("Unpaved street seam at "+p);
        return new Paving(Map.copyOf(result),Set.copyOf(reds),Set.copyOf(seam));
    }
    private static void stamp(Line s,Set<Cell> roads,Map<P,Surface> result){
        double vx=s.b.x-s.a.x,vz=s.b.z-s.a.z;
        int extend=(int)Math.ceil(Math.max(s.from,s.to));
        double den=vx*vx+vz*vz;
        for(int x=Math.min(s.a.x,s.b.x)-extend;x<=Math.max(s.a.x,s.b.x)+extend;x++)
            for(int z=Math.min(s.a.z,s.b.z)-extend;z<=Math.max(s.a.z,s.b.z)+extend;z++){
                double f=den==0?0:Math.clamp(((x-s.a.x)*vx+(z-s.a.z)*vz)/den,0,1);
                double radius=s.from+(s.to-s.from)*f;
                double a=x-(s.a.x+f*vx),b=z-(s.a.z+f*vz);
                if(Math.abs(a)+Math.abs(b)>radius)continue;
                var p=new P(x,z);if(roads.contains(p.chunk()))color(result,p,s.ground);
            }
    }
    private static void color(Map<P,Surface> m,P p,Surface t){
        m.merge(p,t,(a,b)->a==Surface.BRICK||b==Surface.BRICK?Surface.BRICK:Surface.SETTS);
    }
    static List<Cell> link(Map<Cell,Road> m,Cell start,Set<Cell> targets){
        if(!m.containsKey(start))throw new IllegalArgumentException("Public destination not connected: "+start);
        var next=new ArrayDeque<Cell>();var prior=new HashMap<Cell,Cell>();
        next.add(start);prior.put(start,start);
        while(!next.isEmpty()){
            var at=next.removeFirst();
            if(targets.contains(at)){
                var result=new ArrayList<Cell>();
                var p=at;result.add(p);
                while(!p.equals(start)){p=prior.get(p);result.add(p);}
                return result;
            }
            for(var k:Side.values())if(m.get(at).joins().contains(k)){
                var p=at.move(k);if(!prior.containsKey(p)){prior.put(p,at);next.addLast(p);}
            }
        }
        throw new IllegalArgumentException("Street cannot reach gate or civic square: "+start);
    }
}
