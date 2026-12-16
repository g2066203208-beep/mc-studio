package dev.realwalkers.territory;

import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;
import java.util.*;

/** Grow connected streets from observed paving and trip destinations; never impose a periodic lattice. */
public final class CapitalOrganicStreets {
    private CapitalOrganicStreets(){}
    public record RoyalSite(Cell origin, Side facing, Set<Cell> grounds, Cell approach){}
    private record Step(Cell at,double cost){}
    public static RoyalSite selectPalace(Map<Cell,Survey> land,Cell plaza,Set<Cell> trade){
        return land.keySet().stream().flatMap(origin->Arrays.stream(Side.values())
          .map(s->royal(origin,s,land,plaza,trade)).filter(Objects::nonNull))
          .min(Comparator.comparingInt((RoyalSite s)->distance(s.approach(),plaza)*3+
             s.grounds().stream().mapToInt(c->distance(c,plaza)).sum())
          .thenComparing(RoyalSite::origin).thenComparing(RoyalSite::facing))
          .orElseThrow(()->new IllegalStateException("No clear nine-chunk palace precinct facing an approach"));
    }
    private static RoyalSite royal(Cell origin,Side side,Map<Cell,Survey> land,Cell plaza,Set<Cell> trade){
        var footprint=new TreeSet<Cell>();
        for(int dx=0;dx<3;dx++)for(int dz=0;dz<3;dz++){
            var c=new Cell(origin.x()+dx,origin.z()+dz);var row=land.get(c);
            if(row==null||row.use()!=Use.VACANT||trade.contains(c))return null;
            footprint.add(c);
        }
        var frontage=switch(side){
            case NORTH->new Cell(origin.x()+1,origin.z());case SOUTH->new Cell(origin.x()+1,origin.z()+2);
            case EAST->new Cell(origin.x()+2,origin.z()+1);case WEST->new Cell(origin.x(),origin.z()+1);
        };
        var approach=frontage.move(side);
        if(distance(approach,plaza)>9||!seam(land,frontage,side))return null;
        return new RoyalSite(origin,side,Set.copyOf(footprint),approach);
    }
    public static Set<Cell> grow(long seed,Map<Cell,Survey> land,Cell center,Collection<Gate> gates,
           Collection<Cell> existingConnected, RoyalSite palace){
        if(!land.containsKey(center))throw new IllegalArgumentException("Missing market center");
        Set<Cell> keep=palace==null?Set.of():palace.grounds();
        var net=new TreeSet<Cell>(existingConnected);
        net.removeAll(keep);
        net.add(center);
        for(var g:gates)addPath(net,route(land,g.innerApron(),net,keep,seed,true));
        if(palace!=null){
            addPath(net,route(land,palace.approach(),net,keep,seed,true));
            var left=(palace.facing()==Side.NORTH||palace.facing()==Side.SOUTH)?Side.WEST:Side.NORTH;
            for(var verge:List.of(palace.approach().move(left),palace.approach().move(left.opposite())))
                addPath(net,route(land,verge,net,keep,seed,true));
        }
        // Existing village routes remain; a minor old lane rejoins the center rather than disappearing.
        for(var r:land.values())if(r.use()==Use.OLD_STREET&&!keep.contains(r.cell())&&!net.contains(r.cell()))
            addPath(net,route(land,r.cell(),net,keep,seed,true));
        var purpose=new ArrayList<Cell>();
        for(int dx:new int[]{-1,1})for(int dz:new int[]{-1,1}){
            Cell best=null;long bestScore=Long.MIN_VALUE;
            for(var cell:land.keySet()){
                int a=(cell.x()-center.x())*dx,b=(cell.z()-center.z())*dz;
                if(a<2||b<2||keep.contains(cell))continue;
                int d=distance(cell,center);if(d<5)continue;
                long score=12L*d+Math.floorMod(noise(seed,cell),49)-4L*Math.abs(a-b);
                if(score>bestScore){best=cell;bestScore=score;}
            }
            if(best!=null)purpose.add(best);
        }
        for(var c:purpose)addPath(net,route(land,c,net,keep,seed,false));
        int target=land.size()*34/100;
        // Add branches only if they reach an underserved group of buildable parcels.
        for(int pass=0;pass<Math.max(10,land.size()/10)&&net.size()<target;pass++){
            Cell dest=null;long score=Long.MIN_VALUE;
            for(var row:land.values()){
                var c=row.cell();
                if(keep.contains(c)||net.contains(c)||row.use()!=Use.VACANT)continue;
                int d=net.stream().mapToInt(n->distance(n,c)).min().orElse(0);
                if(d<2)continue;
                long value=d*45L+Math.floorMod(noise(seed+17L*pass,c),97);
                if(value>score){score=value;dest=c;}
            }
            if(dest==null)break;
            var branch=route(land,dest,net,keep,seed^pass*1637L,false);
            if(branch.isEmpty())break;
            addPath(net,branch);
        }
        return Collections.unmodifiableSet(net);
    }
    private static void addPath(Set<Cell> to,List<Cell> path){to.addAll(path);}
    static boolean seam(Map<Cell,Survey> l,Cell c,Side s){
        var a=l.get(c);var b=l.get(c.move(s));
        return a!=null&&b!=null&&a.use()!=Use.PROTECTED&&b.use()!=Use.PROTECTED&&a.floorY()==b.floorY()
          &&a.ports().contains(s)&&b.ports().contains(s.opposite());
    }
    public static List<Cell> route(Map<Cell,Survey> land,Cell start,Set<Cell> destination,Set<Cell> excluded,long seed,boolean carts){
        if(!land.containsKey(start)||excluded.contains(start)||land.get(start).use()==Use.PROTECTED)return List.of();
        var pending=new PriorityQueue<Step>(Comparator.comparingDouble(Step::cost).thenComparing(Step::at));
        var costs=new HashMap<Cell,Double>();var prior=new HashMap<Cell,Cell>();
        pending.add(new Step(start,0));costs.put(start,0.0);
        while(!pending.isEmpty()){
            var here=pending.remove();var cell=here.at();
            if(here.cost()>costs.get(cell)+1e-9)continue;
            if(destination.contains(cell)){
                var path=new ArrayList<Cell>();Cell at=cell;
                while(at!=null){path.add(at);at=prior.get(at);}
                Collections.reverse(path);return List.copyOf(path);
            }
            for(var side:Side.values()){
                var next=cell.move(side);
                if(excluded.contains(next)||!seam(land,cell,side))continue;
                var row=land.get(next);
                double ground=(row.use()==Use.OLD_STREET||row.use()==Use.PLAZA)?.40:1.0;
                int localDepth=0;for(var cardinal:Side.values())if(!land.containsKey(next.move(cardinal)))localDepth++;
                double irregular=(Math.floorMod(noise(seed,next),113)/112.0)*.58;
                double cost=here.cost()+ground+localDepth*(carts?.45:.24)+irregular;
                if(cost+1e-9<costs.getOrDefault(next,Double.POSITIVE_INFINITY)){
                    costs.put(next,cost);prior.put(next,cell);pending.add(new Step(next,cost));
                }
            }
        }
        return List.of();
    }
    static int distance(Cell a,Cell b){return Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z());}
    static long noise(long s,Cell c){
        long x=s^c.x()*0x9E3779B97F4A7C15L^c.z()*0xD1B54A32D192ED03L;
        x=(x^(x>>>30))*0xBF58476D1CE4E5B9L;x=(x^(x>>>27))*0x94D049BB133111EBL;return x^(x>>>31);
    }
}
