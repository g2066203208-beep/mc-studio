package dev.realwalkers.city;

import java.util.List;
import java.util.stream.IntStream;

/** Standalone deterministic test: L-shaped parcels keep all eight exterior chunk sides. */
public final class CityChunkBoundaryTest {
    public static void main(String[] args) {
        var terrain=IntStream.rangeClosed(-5,5).boxed().flatMap(x->IntStream.rangeClosed(-5,5)
            .mapToObj(z->new CityPlanner.Tile(x,z,64,false,false))).toList();
        var plan=CityPlanner.plan(23,List.of(new CityPlanner.Request("villager_start",0,0,3)),terrain);
        var city=plan.cities().getFirst();
        var edges=CityChunkBoundary.from(plan);
        if(edges.size()!=8 || edges.size()!=city.enclosure().size())throw new AssertionError(edges);
        for(var e:edges){
            int length=Math.abs(e.x()-e.x2())+Math.abs(e.z()-e.z2());
            if(length!=16 || Math.floorMod(e.x(),16)!=0 || Math.floorMod(e.z(),16)!=0)
                throw new AssertionError(e);
        }
        if(!CityChunkBoundary.from(new CityPlanner.Plan(0,List.of(),List.of())).isEmpty())
            throw new AssertionError("empty layout must not draw a border");
        System.out.println("GODONE_CHUNK_BOUNDARY TEST_OK edges="+edges.size());
    }
}
