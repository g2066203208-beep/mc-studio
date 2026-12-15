package dev.realwalkers.city;

import java.util.LinkedHashMap;
import java.util.List;

/** Converts planned enclosure edges to one perimeter segment per exposed chunk side. */
public final class CityChunkBoundary {
    private CityChunkBoundary() {}
    public static final int CHUNK_BLOCKS=16;
    public record Segment(int x,int z,int x2,int z2,int uvSign) {}
    private record LineKey(int x,int z,int x2,int z2) {}
    public static List<Segment> from(CityPlanner.Plan plan){
        var result=new LinkedHashMap<LineKey,Segment>();
        for(var city:plan.cities())for(var edge:city.enclosure()){
            int x=Math.multiplyExact(edge.point().x(),CHUNK_BLOCKS);
            int z=Math.multiplyExact(edge.point().z(),CHUNK_BLOCKS);
            int xx=Math.addExact(x,CHUNK_BLOCKS),zz=Math.addExact(z,CHUNK_BLOCKS);
            var segment=switch(edge.side()){
                case NORTH -> new Segment(x,z,xx,z,-1);
                case SOUTH -> new Segment(x,zz,xx,zz,1);
                case EAST -> new Segment(xx,z,xx,zz,-1);
                case WEST -> new Segment(x,z,x,zz,1);
            };
            result.putIfAbsent(new LineKey(segment.x(),segment.z(),segment.x2(),segment.z2()),segment);
        }
        return List.copyOf(result.values());
    }
}
