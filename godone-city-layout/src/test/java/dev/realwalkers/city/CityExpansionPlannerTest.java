package dev.realwalkers.city;

import java.util.*;
import java.util.stream.IntStream;

public final class CityExpansionPlannerTest {
    private static Optional<CityExpansionPlanner.Road> connect(CityPlanner.Plan p,String a,String b,Collection<CityPlanner.Tile> t){
        var result=IntercityRoadPlanner.route(p,a,b,t,Set.of(),IntercityRoadPlanner.Options.gentle());
        return result.status()==IntercityRoadPlanner.Status.FOUND
            ?Optional.of(new CityExpansionPlanner.Road(result.path(),result.distanceChunks()*16L,result.maxRise()))
            :Optional.empty();
    }
    public static void main(String[] args){
        var dry=IntStream.rangeClosed(-12,12).boxed()
            .flatMap(x->IntStream.rangeClosed(-12,12).mapToObj(z->new CityPlanner.Tile(x,z,64,false,false))).toList();
        var origin=CityPlanner.plan(716,List.of(new CityPlanner.Request("founder",0,0,5)),dry);
        var i=new CitySiteSelector.Intent("settlement_two",7,6);
        var ready=CityExpansionPlanner.append(origin,"founder",i,dry,Set.of(),CityExpansionPlannerTest::connect);
        if(!ready.status().equals("READY")||ready.plan().cities().size()!=2
            ||!ready.plan().cities().getFirst().equals(origin.cities().getFirst())
            ||ready.road().isEmpty())throw new AssertionError(ready);
        var reverse=new ArrayList<>(dry);Collections.reverse(reverse);
        var reorder=CityExpansionPlanner.append(origin,"founder",i,reverse,Set.of(),CityExpansionPlannerTest::connect);
        if(!reorder.equals(ready))throw new AssertionError("order changed outcome");
        var a=origin.cities().getFirst().gate();var outside=a.side().from(a.point());
        var barrier=dry.stream().map(t->t.point().equals(outside)?new CityPlanner.Tile(t.x(),t.z(),t.y(),true,false):t).toList();
        var wait=CityExpansionPlanner.append(origin,"founder",i,barrier,Set.of(),CityExpansionPlannerTest::connect);
        if(wait.road().isPresent()||!wait.plan().equals(origin)||!wait.status().equals("NO_SAFE_ROAD"))
            throw new AssertionError(wait);
        System.out.println("GODONE_CITY_EXPANSION_TEST_OK gates="+ready.gatesTried()+" path="+ready.road().orElseThrow().chunks().size()+" blocked=deferred original=unchanged");
    }
}
