package dev.realwalkers.worldgen;

import dev.realwalkers.worldgen.NationLayoutPlanner.Cell;
import dev.realwalkers.worldgen.RoadFootpath.Surface;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Collect separate loaded windows for one pinned corridor, with a bounded age. Not construction approval. */
final class RoadSurfaceLedger {
    private record ChunkSample(long tick, Map<Integer,Surface> columns) {}
    private final List<Cell> corridor;
    private final Set<Cell> allowed;
    private final long maxAge;
    private final Map<Cell,ChunkSample> samples=new HashMap<>();

    RoadSurfaceLedger(List<Cell> corridor,long maxAge) {
        this.corridor=List.copyOf(corridor);
        allowed=new LinkedHashSet<>(corridor);
        if(corridor.isEmpty()||corridor.size()>RoadFootpath.MAX_CORRIDOR_CHUNKS||allowed.size()!=corridor.size()
            ||maxAge<=0||maxAge>72_000)throw new IllegalArgumentException("invalid corridor or sample age");
        for(int i=1;i<corridor.size();i++){
            var a=corridor.get(i-1);
            var b=corridor.get(i);
            if(Math.abs((long)a.x()-b.x())+Math.abs((long)a.z()-b.z())!=1)
                throw new IllegalArgumentException("corridor is not edge-connected");
        }
        this.maxAge=maxAge;
    }

    /** Caller submits only whole chunks; an empty set of safe columns is still a known obstruction. */
    boolean record(Cell cell,long tick,Map<Integer,Surface> columns) {
        if(!allowed.contains(cell)||tick<0||columns.size()>256
            ||columns.keySet().stream().anyMatch(key->key==null||key<0||key>=256))return false;
        var old=samples.get(cell);
        if(old!=null&&tick<old.tick)return false;
        samples.put(cell,new ChunkSample(tick,Map.copyOf(columns)));
        return true;
    }

    List<Cell> missing(long tick) {
        return corridor.stream().filter(c->{
            var sample=samples.get(c);
            return sample==null||tick<sample.tick||tick-sample.tick>maxAge;
        }).toList();
    }

    Optional<RoadFootpath.Terrain> snapshot(long tick) {
        if(!missing(tick).isEmpty())return Optional.empty();
        var frozen=Map.copyOf(samples);
        return Optional.of((x,z)->{
            var c=frozen.get(new Cell(x>>4,z>>4));
            return c==null?Optional.empty():Optional.ofNullable(c.columns.get(localIndex(x,z)));
        });
    }
    static int localIndex(int x,int z){return (x&15)|((z&15)<<4);}
}
