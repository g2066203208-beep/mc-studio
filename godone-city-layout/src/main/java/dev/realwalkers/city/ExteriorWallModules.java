package dev.realwalkers.city;

import java.util.*;

/** Selects the outside coast of claimed chunks. An internal gap never receives a second ring of wall. */
public final class ExteriorWallModules {
    private ExteriorWallModules(){}
    public record Face(CityPlanner.Point chunk,CityPlanner.Side side,CityPlanner.Point from,CityPlanner.Point to) {
        /** Candidate wall line on the inside of the owning chunk; final grade/obstacles must be surveyed. */
        public CityPlanner.Point blockAt(int offset,int inset){
            if(offset<0||offset>=16||inset<1||inset>14)throw new IllegalArgumentException("Outside edge module");
            int x=chunk.x()*16,z=chunk.z()*16;
            return switch(side){
                case NORTH ->new CityPlanner.Point(x+offset,z+inset);
                case SOUTH ->new CityPlanner.Point(x+offset,z+15-inset);
                case WEST  ->new CityPlanner.Point(x+inset,z+offset);
                case EAST  ->new CityPlanner.Point(x+15-inset,z+offset);
            };
        }
    }
    public record Outline(List<Face> orderedExterior,Set<CityPlanner.Point> enclosedUnclaimed){
        public Outline{
            orderedExterior=List.copyOf(orderedExterior);
            enclosedUnclaimed=Set.copyOf(enclosedUnclaimed);
        }
        /** Construction requires a single complete legal interior and one simple circuit. */
        public boolean hasCompleteLegalInterior(){return enclosedUnclaimed.isEmpty();}
    }

    public static Optional<Outline> outline(Set<CityPlanner.Point> claimed){
        if(claimed.isEmpty()||claimed.size()>1024)return Optional.empty();
        int minX=Integer.MAX_VALUE,minZ=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,maxZ=Integer.MIN_VALUE;
        for(var p:claimed){
            if(Math.abs((long)p.x())>2_000_000||Math.abs((long)p.z())>2_000_000)return Optional.empty();
            minX=Math.min(minX,p.x()-1);maxX=Math.max(maxX,p.x()+1);minZ=Math.min(minZ,p.z()-1);maxZ=Math.max(maxZ,p.z()+1);
        }
        if((long)(maxX-minX+1)*(maxZ-minZ+1)>90_000)return Optional.empty();
        var outside=new HashSet<CityPlanner.Point>();
        var q=new ArrayDeque<CityPlanner.Point>();
        var seed=new CityPlanner.Point(minX,minZ); q.add(seed);outside.add(seed);
        while(!q.isEmpty()){
            var p=q.remove();
            for(var d:CityPlanner.Side.values()){
                var n=d.from(p);
                if(n.x()>=minX&&n.x()<=maxX&&n.z()>=minZ&&n.z()<=maxZ&&!claimed.contains(n)&&outside.add(n))q.add(n);
            }
        }
        var gaps=new HashSet<CityPlanner.Point>();
        for(int z=minZ;z<=maxZ;z++)for(int x=minX;x<=maxX;x++){
            var p=new CityPlanner.Point(x,z);
            if(!claimed.contains(p)&&!outside.contains(p))gaps.add(p);
        }
        var link=new TreeMap<CityPlanner.Point,Face>(Comparator.comparingInt(CityPlanner.Point::x).thenComparingInt(CityPlanner.Point::z));
        for(var p:claimed){
            var e=new CityPlanner.Point(p.x()+1,p.z());
            var s=new CityPlanner.Point(p.x(),p.z()+1);
            var se=new CityPlanner.Point(p.x()+1,p.z()+1);
            for(var d:CityPlanner.Side.values()){
                if(!outside.contains(d.from(p)))continue;
                var f=switch(d){
                    case NORTH->new Face(p,d,p,e);
                    case EAST->new Face(p,d,e,se);
                    case SOUTH->new Face(p,d,se,s);
                    case WEST->new Face(p,d,s,p);
                };
                if(link.putIfAbsent(f.from(),f)!=null)return Optional.empty();
            }
        }
        if(link.isEmpty())return Optional.empty();
        var loop=new ArrayList<Face>();
        var start=link.firstKey();var p=start;
        do {
            var f=link.remove(p);
            if(f==null)return Optional.empty();
            loop.add(f);p=f.to();
        }while(!p.equals(start));
        if(!link.isEmpty())return Optional.empty();
        return Optional.of(new Outline(loop,gaps));
    }
}
