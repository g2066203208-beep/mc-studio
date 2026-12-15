package dev.realwalkers.city;

import java.util.*;
public final class TradeJourneyPlannerTest {
    private static List<RoadSurfacePlanner.Step> road(int length) {
        var out=new ArrayList<RoadSurfacePlanner.Step>();
        for(int x=0;x<=length;x++)out.add(new RoadSurfacePlanner.Step(new RoadSurfacePlanner.Point(x,0),64));
        return out;
    }
    private static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        var rules=new TradeJourneyPlanner.Rules(2,12000,4,3);
        check(TradeJourneyPlanner.plan(road(129),rules,s->true).isEmpty());
        check(TradeJourneyPlanner.plan(road(2400),rules,s->true).isEmpty());
        check(TradeJourneyPlanner.plan(road(3601),rules,s->true).isEmpty());
        check(TradeJourneyPlanner.plan(road(2700),rules,s->false).isEmpty());
        check(TradeJourneyPlanner.plan(road(2700),rules,s->s.point().x()==1100 || s.point().x()==2301).isEmpty());
        var path=road(2700);
        var f=TradeJourneyPlanner.plan(path,rules,s->Set.of(1100,2200).contains(s.point().x())).orElseThrow();
        check(f.firstStop().x()==1100 && f.secondStop().x()==2200 && f.arrivalTick()==53000);
        var back=TradeJourneyPlanner.plan(path.reversed(),rules,s->Set.of(1100,2200).contains(s.point().x())).orElseThrow();
        check(back.firstStop().x()==2200 && back.secondStop().x()==1100);
        var uneven=road(2700);
        uneven.set(4,new RoadSurfacePlanner.Step(uneven.get(4).point(),68));
        check(TradeJourneyPlanner.plan(uneven,rules,s->true).isEmpty());
        System.out.println("Trade journey checks passed");
    }
}
