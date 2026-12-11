package dev.realwalkers.worldgen;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import dev.realwalkers.worldgen.NationLayoutPlanner.Cell;
import dev.realwalkers.worldgen.RoadFootpath.Point;
import dev.realwalkers.worldgen.RoadFootpath.Surface;

public final class RoadSurfaceLedgerCheck {
    private static void require(boolean value){if(!value)throw new AssertionError("staged terrain ledger");}
    public static void main(String[] args){
        var a=new Cell(-1,0); var b=new Cell(0,0); var c=new Cell(1,0);
        var route=List.of(a,b,c);
        var ledger=new RoadSurfaceLedger(route,60);
        var safe=new HashMap<Integer,Surface>();
        for(int local=0;local<16;local++)safe.put(local,new Surface(1174,true,true,true,true));
        require(ledger.record(a,1,safe)&&ledger.record(c,20,safe));
        require(!ledger.record(new Cell(2,0),20,safe));
        require(ledger.missing(20).equals(List.of(b))&&ledger.snapshot(20).isEmpty());
        require(ledger.record(b,30,safe));
        var snap=ledger.snapshot(30).orElseThrow();
        var start=new Point(-2,1174,0);
        var end=new Point(20,1174,0);
        require(RoadFootpath.refine(route,start,end,snap).orElseThrow().size()==23);
        require(!ledger.record(b,29,Map.of()));
        require(ledger.record(b,32,Map.of()));
        require(RoadFootpath.refine(route,start,end,ledger.snapshot(32).orElseThrow()).isEmpty());
        require(RoadFootpath.refine(route,start,end,snap).orElseThrow().size()==23);
        require(ledger.missing(62).equals(List.of(a))&&ledger.snapshot(62).isEmpty());
        System.out.println("Three windows join only when complete; stale, foreign, re-ordered and newly obstructed terrain handled.");
    }
}
