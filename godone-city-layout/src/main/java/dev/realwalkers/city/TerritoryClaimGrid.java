package dev.realwalkers.city;

import java.util.*;

/** Claims, not physical blocks. Coordinates are chunk X/Z unless stated. */
public final class TerritoryClaimGrid {
    private TerritoryClaimGrid(){}
    public record Site(String owner,int x,int z,int wallRadius){}
    public record Claim(String owner,List<CityPlanner.Point> chunks,List<CityChunkBoundary.Segment> edges) {}
    public static List<Claim> fromWalls(Collection<Site> sites){
        var taken=new HashSet<CityPlanner.Point>();var claims=new ArrayList<Claim>();
        var names=new HashSet<String>();
        for(var s:sites){
            if(s.owner()==null||!s.owner().matches("[a-z0-9_]{1,48}")||!names.add(s.owner())||
                s.wallRadius()<1||s.wallRadius()>511||Math.abs((long)s.x())>29_999_000||Math.abs((long)s.z())>29_999_000)
                throw new IllegalArgumentException("Invalid territory site");
            var cells=new ArrayList<CityPlanner.Point>();
            for(int x=Math.floorDiv(s.x()-s.wallRadius(),16);x<=Math.floorDiv(s.x()+s.wallRadius(),16);x++)
                for(int z=Math.floorDiv(s.z()-s.wallRadius(),16);z<=Math.floorDiv(s.z()+s.wallRadius(),16);z++){
                    var p=new CityPlanner.Point(x,z);
                    if(!taken.add(p))throw new IllegalArgumentException("City claim overlap at "+p);
                    cells.add(p);
                }
            claims.add(new Claim(s.owner(),List.copyOf(cells),perimeter(new HashSet<>(cells))));
        }
        return List.copyOf(claims);
    }
    /** Exterior only: exact ordered segment set from one contiguous, hole-free chunk territory. */
    public static List<CityChunkBoundary.Segment> perimeter(Set<CityPlanner.Point> cells){
        if(cells.isEmpty()||cells.size()>4096)throw new IllegalArgumentException("Invalid chunk count");
        if(cells.stream().anyMatch(p->Math.abs((long)p.x())>1_875_000L||Math.abs((long)p.z())>1_875_000L))throw new IllegalArgumentException("Chunk outside safe path");
        var ordered=cells.stream().sorted(Comparator.comparingInt(CityPlanner.Point::x).thenComparingInt(CityPlanner.Point::z)).toList();
        int minX=ordered.getFirst().x()-1,maxX=ordered.getLast().x()+1;
        int minZ=ordered.stream().mapToInt(CityPlanner.Point::z).min().orElseThrow()-1;
        int maxZ=ordered.stream().mapToInt(CityPlanner.Point::z).max().orElseThrow()+1;
        if(minX<-1_875_001||maxX>1_875_001||minZ<-1_875_001||maxZ>1_875_001||
           Math.max((long)maxX-minX,(long)maxZ-minZ)>256)throw new IllegalArgumentException("Unsafe territory perimeter extent");
        final int[][] dirs={{0,-1},{1,0},{0,1},{-1,0}};
        var closed=new HashSet<CityPlanner.Point>();var todo=new ArrayDeque<CityPlanner.Point>();
        closed.add(ordered.getFirst());todo.add(ordered.getFirst());
        while(!todo.isEmpty()){
            var p=todo.removeFirst();
            for(var d:dirs){
                var n=new CityPlanner.Point(p.x()+d[0],p.z()+d[1]);
                if(cells.contains(n)&&closed.add(n))todo.add(n);
            }
        }
        if(closed.size()!=cells.size())throw new IllegalArgumentException("Territory is disconnected");
        closed.clear();var first=new CityPlanner.Point(minX,minZ);closed.add(first);todo.add(first);
        while(!todo.isEmpty()){
            var p=todo.removeFirst();
            for(var d:dirs){
                var n=new CityPlanner.Point(p.x()+d[0],p.z()+d[1]);
                if(n.x()>=minX&&n.x()<=maxX&&n.z()>=minZ&&n.z()<=maxZ&&!cells.contains(n)&&closed.add(n))todo.add(n);
            }
        }
        if(closed.size()+cells.size()!=(maxX-minX+1)*(maxZ-minZ+1))
            throw new IllegalArgumentException("Territory contains a hole");
        var edges=new ArrayList<CityChunkBoundary.Segment>();
        for(var p:ordered){
            int x=p.x()*16,z=p.z()*16;
            if(!cells.contains(new CityPlanner.Point(p.x(),p.z()-1)))edges.add(new CityChunkBoundary.Segment(x,z,x+16,z,-1));
            if(!cells.contains(new CityPlanner.Point(p.x()+1,p.z())))edges.add(new CityChunkBoundary.Segment(x+16,z,x+16,z+16,-1));
            if(!cells.contains(new CityPlanner.Point(p.x(),p.z()+1)))edges.add(new CityChunkBoundary.Segment(x,z+16,x+16,z+16,1));
            if(!cells.contains(new CityPlanner.Point(p.x()-1,p.z())))edges.add(new CityChunkBoundary.Segment(x,z,x,z+16,1));
        }
        return List.copyOf(edges);
    }

    public static String ownerAt(List<Claim> claims,int blockX,int blockZ){
        var p=new CityPlanner.Point(Math.floorDiv(blockX,16),Math.floorDiv(blockZ,16));
        for(var claim:claims)if(claim.chunks().contains(p))return claim.owner();
        return null;
    }
}
