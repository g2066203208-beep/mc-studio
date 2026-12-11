package dev.realwalkers.worldgen;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Read-only refinement from a regional chunk corridor to a verified walking centerline. */
public final class RoadFootpath {
    private static final int MAX_CORRIDOR_CHUNKS=96;
    private static final int[][] DIRS={{1,0},{0,1},{-1,0},{0,-1}};
    private RoadFootpath() {}
    public record Point(int x,int y,int z) {}
    private record Column(int x,int z) {
        NationLayoutPlanner.Cell chunk(){return new NationLayoutPlanner.Cell(x>>4,z>>4);}
    }
    public record Surface(int feetY,boolean sturdy,boolean dry,boolean twoBlocksClear,boolean threeBlocksClear) {
        boolean safe(){return sturdy&&dry&&twoBlocksClear;}
    }
    /** Reads one column from an already loaded snapshot. Unknown/unloaded columns return empty. */
    @FunctionalInterface public interface Terrain {Optional<Surface> at(int x,int z);}

    public static Optional<List<Point>> refine(List<NationLayoutPlanner.Cell> corridor,
                                                Point start,Point end,Terrain terrain) {
        Objects.requireNonNull(corridor);
        Objects.requireNonNull(start);
        Objects.requireNonNull(end);
        Objects.requireNonNull(terrain);
        if(corridor.isEmpty()||corridor.size()>MAX_CORRIDOR_CHUNKS)return Optional.empty();
        for(int i=1;i<corridor.size();i++){
            var a=corridor.get(i-1);var b=corridor.get(i);
            if(Math.abs((long)a.x()-b.x())+Math.abs((long)a.z()-b.z())!=1)return Optional.empty();
        }
        Column first=new Column(start.x,start.z),last=new Column(end.x,end.z);
        if(!first.chunk().equals(corridor.getFirst())||!last.chunk().equals(corridor.getLast()))return Optional.empty();
        Set<NationLayoutPlanner.Cell> allowed=Set.copyOf(corridor);
        Map<Column,Optional<Surface>> surfaces=new HashMap<>();
        var source=sample(first,terrain,surfaces);var target=sample(last,terrain,surfaces);
        if(source.isEmpty()||target.isEmpty()||source.get().feetY!=start.y||target.get().feetY!=end.y)return Optional.empty();
        ArrayDeque<Column> pending=new ArrayDeque<>();
        Map<Column,Column> previous=new HashMap<>();
        previous.put(first,null);pending.add(first);
        while(!pending.isEmpty()){
            Column here=pending.remove();
            int height=surfaces.get(here).orElseThrow().feetY;
            if(here.equals(last)){
                List<Point> result=new ArrayList<>();
                for(Column c=here;c!=null;c=previous.get(c))
                    result.add(new Point(c.x,surfaces.get(c).orElseThrow().feetY,c.z));
                Collections.reverse(result);
                return Optional.of(List.copyOf(result));
            }
            for(int[] dir:DIRS){
                Column next=new Column(here.x+dir[0],here.z+dir[1]);
                if(!allowed.contains(next.chunk())||previous.containsKey(next))continue;
                var nextSurface=sample(next,terrain,surfaces);
                if(nextSurface.isEmpty())continue;
                long rise=(long)nextSurface.get().feetY-height;
                // The lower column also needs a third free block for the head during a step.
                if(Math.abs(rise)>1 || rise>0&&!surfaces.get(here).orElseThrow().threeBlocksClear ||
                    rise<0&&!nextSurface.get().threeBlocksClear)continue;
                previous.put(next,here);pending.add(next);
            }
        }
        return Optional.empty();
    }
    private static Optional<Surface> sample(Column c,Terrain terrain,Map<Column,Optional<Surface>> cache){
        return cache.computeIfAbsent(c,key->terrain.at(key.x,key.z).filter(Surface::safe));
    }
}
