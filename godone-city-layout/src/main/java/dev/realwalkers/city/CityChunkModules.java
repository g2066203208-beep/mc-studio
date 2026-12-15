package dev.realwalkers.city;
import java.util.*;
import java.util.function.ToIntFunction;

/** Shared deterministic partition for city infrastructure. Seam coordinates stay in world space. */
public final class CityChunkModules {
    private CityChunkModules() {}
    public record Segment<T>(CityPlanner.Point chunk,List<T> pieces) {
        public Segment { pieces=List.copyOf(pieces); }
    }
    public static <T> List<Segment<T>> partition(Collection<T> pieces,ToIntFunction<T> x,ToIntFunction<T> z){
        var chunks=new TreeMap<CityPlanner.Point,List<T>>(Comparator.comparingInt(CityPlanner.Point::x).thenComparingInt(CityPlanner.Point::z));
        for(var p:pieces)chunks.computeIfAbsent(new CityPlanner.Point(x.applyAsInt(p)>>4,z.applyAsInt(p)>>4),k->new ArrayList<>()).add(p);
        return chunks.entrySet().stream().map(e->new Segment<>(e.getKey(),e.getValue())).toList();
    }
}
