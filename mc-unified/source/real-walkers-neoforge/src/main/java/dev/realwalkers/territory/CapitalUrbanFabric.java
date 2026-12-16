package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;
import static dev.realwalkers.territory.CapitalPavedNetwork.P;

/** Lot-first infill: pack an actual surveyed free envelope, then reserve walking links to the existing street network. */
public final class CapitalUrbanFabric {
    private CapitalUrbanFabric(){}
    public record Grid(int minX,int minZ,int width,int depth,Set<Cell> allowed,BitSet walk,BitSet clear,BitSet reserved,BitSet network){
        int index(int x,int z){int a=x-minX,b=z-minZ;return a<0||a>=width||b<0||b>=depth?-1:b*width+a;}
        int index(P p){return index(p.x(),p.z());}
        P point(int n){return new P(minX+n%width,minZ+n/width);}
        boolean walk(P p){int n=index(p);return n>=0&&walk.get(n);}
        boolean available(P p,BitSet taken){
            int n=index(p);return n>=0&&clear.get(n)&&!reserved.get(n)&&!taken.get(n);
        }
    }
    public enum Size {
        LONG(5,12), SHOP(6,10), CORNER(7,9);
        final int width,depth;Size(int x,int z){width=x;depth=z;}
    }
    public record Lot(Cell origin,int x,int z,int width,int depth,Side front,Size form,long shade){
        P porch(){
            int m=(form.width-1)/2;
            return switch(front){
                case NORTH->new P(x+m,z-1);case SOUTH->new P(x+width-1-m,z+depth);
                case EAST->new P(x+width,z+m);case WEST->new P(x-1,z+depth-1-m);
            };
        }
    }
    public record Plan(List<Lot> houses,Set<P> narrowedLanes,int initiallyPacked,int rejected){}
    public static Plan plan(Grid g,long seed,int cap) {
        var proposed=new ArrayList<Lot>();
        var taken=new BitSet(g.width*g.depth);
        var district=new ArrayList<>(g.allowed);
        district.sort(Comparator.<Cell>comparingInt(c->-merit(g,c)).thenComparingLong(c->CapitalOrganicStreets.noise(seed,c)).thenComparing(Cell::compareTo));
        for(var c:district){
            for(int round=0;round<3&&proposed.size()<cap;round++){
                var b=best(g,c,taken,seed+31L*round);
                if(b==null)break;
                reserve(g,b,taken,true);proposed.add(b);
            }
        }
        // Only now route door approaches. Unreachable proposals are dropped; their exact footprint returns to the walking graph.
        var network=(BitSet)g.network.clone();
        var paths=new LinkedHashSet<P>();
        var accepted=new ArrayList<Lot>();
        var pending=new ArrayList<>(proposed);
        for(int round=0;round<6&&!pending.isEmpty();round++){
            boolean advanced=false;
            for(var it=pending.iterator();it.hasNext();){
                var home=it.next();var lane=find(g,taken,network,home.porch(),22);
                if(lane.isEmpty())continue;
                for(P p:lane){paths.add(p);network.set(g.index(p));}
                accepted.add(home);it.remove();advanced=true;
            }
            if(!pending.isEmpty()&&!advanced){
                var unlucky=pending.removeLast();reserve(g,unlucky,taken,false);
            }
        }
        for(var l:pending)reserve(g,l,taken,false);
        // One last pass can route around all discarded envelopes.
        for(var home:pending){
            var unavailable=(BitSet)taken.clone();unavailable.or(network);
            if(!canFit(g,home,unavailable))continue;
            reserve(g,home,taken,true);
            var lane=find(g,taken,network,home.porch(),24);
            if(lane.isEmpty()){reserve(g,home,taken,false);continue;}
            for(var p:lane){paths.add(p);network.set(g.index(p));}
            accepted.add(home);
        }
        var twoWide=new LinkedHashSet<>(paths);
        for(var p:paths)for(var s:Side.values()){
            var q=p.step(s);int n=g.index(q);
            if(n>=0&&!taken.get(n)&&g.walk.get(n)&&(!g.reserved.get(n)||g.network.get(n))&&
                Math.floorMod(q.x()+q.z(),2)==0)twoWide.add(q);
        }
        return new Plan(List.copyOf(accepted),Set.copyOf(twoWide),proposed.size(),proposed.size()-accepted.size());
    }
    static int merit(Grid g,Cell chunk){
        int n=0;for(int x=0;x<16;x++)for(int z=0;z<16;z++){
            int idx=g.index(16*chunk.x()+x,16*chunk.z()+z);
            if(idx>=0&&g.clear.get(idx)&&!g.reserved.get(idx))n++;
        }
        return n;
    }
    private static Lot best(Grid g,Cell c,BitSet taken,long seed){
        if(merit(g,c)<45)return null;
        Lot best=null;long bestScore=Long.MIN_VALUE;
        int ox=c.x()*16,oz=c.z()*16;
        for(var form:Size.values())for(var facing:Side.values()){
            boolean swap=facing==Side.EAST||facing==Side.WEST;int w=swap?form.depth:form.width,d=swap?form.width:form.depth;
            for(int x=0;x<=16-w;x++)for(int z=0;z<=16-d;z++){
                long shade=CapitalOrganicStreets.noise(seed^((long)(ox+x)<<32)^(oz+z)*17L+facing.ordinal()*43L,c);
                var b=new Lot(c,ox+x,oz+z,w,d,facing,form,shade);
                if(!canFit(g,b,taken))continue;
                P f=b.porch();if(!g.walk(f))continue;
                int first=g.index(f);if(first<0||taken.get(first))continue;
                int edge=0;for(var s:Side.values()){
                    P q=f.step(s);
                    int a=g.index(q);if(a>=0&&g.network.get(a))edge++;
                }
                // The existing narrow frontages are kerb-to-door, not wide suburban setbacks.
                long score=w*d+edge*23+Math.floorMod(shade,25)-Math.min(x,16-w-x)-Math.min(z,16-d-z);
                if(score>bestScore){bestScore=score;best=b;}
            }
        }
        return best;
    }
    private static boolean canFit(Grid g,Lot b,BitSet taken){
        for(int x=b.x;x<b.x+b.width;x++)for(int z=b.z;z<b.z+b.depth;z++)
            if(!g.available(new P(x,z),taken))return false;
        return true;
    }
    private static void reserve(Grid g,Lot b,BitSet taken,boolean v){
        for(int x=b.x;x<b.x+b.width;x++)for(int z=b.z;z<b.z+b.depth;z++)taken.set(g.index(x,z),v);
    }
    static List<P> find(Grid g,BitSet taken,BitSet roads,P start,int max){
        int first=g.index(start);if(first<0||!g.walk.get(first)||taken.get(first))return List.of();
        var q=new ArrayDeque<P>();var prev=new HashMap<P,P>();
        q.add(start);prev.put(start,start);
        while(!q.isEmpty()){
            var a=q.removeFirst();if(roads.get(g.index(a))){
                var route=new ArrayList<P>();
                for(var p=a;;p=prev.get(p)){route.add(p);if(p.equals(start))return route;}
            }
            if(CapitalExitPlan.distance(start,a)>=max)continue;
            for(var s:Side.values()){
                var b=a.step(s);int id=g.index(b);
                if(id>=0&&g.walk.get(id)&&!taken.get(id)&&!prev.containsKey(b)){prev.put(b,a);q.addLast(b);}
            }
        }
        return List.of();
    }
}
