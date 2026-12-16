package dev.realwalkers.territory;

import java.util.*;
/** Siting only. Caller supplies measured grade/clearance, rights, protected carriage trace/aisles and occupied facilities. */
public final class CapitalShoulderInfill {
    public record Point(int x,int z){}
    public record Rect(int x,int z,int width,int depth){
        public Rect {if(width<=0||depth<=0)throw new IllegalArgumentException("positive rectangle required");}
        public int east(){return Math.addExact(x,width-1);}
        public int south(){return Math.addExact(z,depth-1);}
        public boolean contains(int a,int b){return a>=x&&a<=east()&&b>=z&&b<=south();}
        public boolean overlaps(Rect o){return x<=o.east()&&o.x<=east()&&z<=o.south()&&o.z<=south();}
        public int distance(Point p){return Math.max(Math.max(x-p.x,p.x-east()),Math.max(z-p.z,p.z-south()));}
    }
    public enum Along { NORTH_SOUTH, WEST_EAST }
    public enum Face { NORTH,EAST,SOUTH,WEST }
    /** Walk strip shares the measured axis. Its continuity is tested for 2 blocks beyond the host parcel. */
    public record Shoulder(String id,Rect parcel,Rect walk,Along along){}
    public interface Ground {
        /** Entire footprint column can be built above its original paving, not merely empty at foot level. */
        boolean buildable(int x,int z);
        /** Continuous right-of-way, clear at foot, head and overhead levels. */
        boolean pedestrian(int x,int z);
    }
    public record Candidate(String plot,Rect footprint,Point doorstep,Face front,int carriageDistance){}
    private CapitalShoulderInfill(){}
    public static List<Candidate> candidates(List<Shoulder> lots,Ground g,List<Point> carriageTrace,
          List<Rect> facilities,int frontage,int thickness,int edgeBuffer,int carriageSetback){
        Objects.requireNonNull(g);Objects.requireNonNull(carriageTrace);Objects.requireNonNull(facilities);
        if(frontage<3||thickness<3||edgeBuffer<1||carriageSetback<1)throw new IllegalArgumentException("unsafe size or clearance");
        if(carriageTrace.isEmpty())return List.of(); // missing route data is not an empty route
        var out=new ArrayList<Candidate>();
        for(Shoulder p:lots){
            Rect a=p.parcel,w=p.walk;
            if(!a.contains(w.x,w.z)||!a.contains(w.east(),w.south())||!continuous(p,g,facilities))continue;
            if(p.along==Along.NORTH_SOUTH){
                int len=a.depth-2*edgeBuffer;
                if(len<frontage)continue;
                int z=a.z+(a.depth-frontage)/2;
                add(out,p,new Rect(w.x-thickness,z,thickness,frontage),Face.EAST,g,carriageTrace,facilities,carriageSetback);
                add(out,p,new Rect(w.east()+1,z,thickness,frontage),Face.WEST,g,carriageTrace,facilities,carriageSetback);
            }else{
                int len=a.width-2*edgeBuffer;
                if(len<frontage)continue;
                int x=a.x+(a.width-frontage)/2;
                add(out,p,new Rect(x,w.z-thickness,frontage,thickness),Face.SOUTH,g,carriageTrace,facilities,carriageSetback);
                add(out,p,new Rect(x,w.south()+1,frontage,thickness),Face.NORTH,g,carriageTrace,facilities,carriageSetback);
            }
        }
        return out.stream().sorted(Comparator.comparingInt((Candidate c)->distanceRank(c.carriageDistance,carriageSetback))
                .thenComparing(Candidate::plot).thenComparingInt(c->c.footprint.x).thenComparingInt(c->c.footprint.z)).toList();
    }
    private static int distanceRank(int d,int minimum){return Math.abs(d-(minimum+4));}
    private static boolean continuous(Shoulder p,Ground g,List<Rect> facilities){
        Rect a=p.parcel,w=p.walk;
        Rect protectedWalk;
        if(p.along==Along.NORTH_SOUTH){
            if(w.width<5||w.z!=a.z||w.depth!=a.depth)return false;
            protectedWalk=new Rect(w.x,a.z-2,w.width,a.depth+4);
        }else{
            if(w.depth<5||w.x!=a.x||w.width!=a.width)return false;
            protectedWalk=new Rect(a.x-2,w.z,a.width+4,w.depth);
        }
        if(facilities.stream().anyMatch(protectedWalk::overlaps))return false;
        for(int z=protectedWalk.z;z<=protectedWalk.south();z++)
          for(int x=protectedWalk.x;x<=protectedWalk.east();x++)if(!g.pedestrian(x,z))return false;
        return true;
    }
    private static void add(List<Candidate> out,Shoulder p,Rect r,Face f,Ground g,List<Point> trace,List<Rect> facilities,int setback){
        if(!p.parcel.contains(r.x,r.z)||!p.parcel.contains(r.east(),r.south())||p.walk.overlaps(r)||facilities.stream().anyMatch(r::overlaps))return;
        int dist=Integer.MAX_VALUE;
        for(Point q:trace){dist=Math.min(dist,Math.max(0,r.distance(q)));if(dist<setback)return;}
        for(int z=r.z;z<=r.south();z++)for(int x=r.x;x<=r.east();x++)if(!g.buildable(x,z))return;
        int mx=r.x+(r.width-1)/2,mz=r.z+(r.depth-1)/2;
        Point door=switch(f){case EAST->new Point(r.east()+1,mz);case WEST->new Point(r.x-1,mz);
            case NORTH->new Point(mx,r.z-1);case SOUTH->new Point(mx,r.south()+1);};
        if(!p.walk.contains(door.x,door.z)||!g.pedestrian(door.x,door.z))return;
        out.add(new Candidate(p.id,r,door,f,dist));
    }
}
