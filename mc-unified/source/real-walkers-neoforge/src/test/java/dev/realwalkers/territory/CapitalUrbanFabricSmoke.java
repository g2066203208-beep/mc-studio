package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;
import static dev.realwalkers.territory.CapitalPavedNetwork.P;
final class CapitalUrbanFabricSmoke {
 public static void main(String[] args){
    var valid=new TreeSet<Cell>();for(int x=0;x<4;x++)for(int z=0;z<4;z++)valid.add(new Cell(x,z));
    var walk=new BitSet(4096);walk.set(0,4096);
    var clear=(BitSet)walk.clone();var roads=new BitSet(4096);var reserve=new BitSet(4096);
    var g=new CapitalUrbanFabric.Grid(0,0,64,64,valid,walk,clear,reserve,roads);
    for(int x=0;x<64;x++)for(int z=27;z<=34;z++){reserve.set(g.index(x,z));roads.set(g.index(x,z));}
    for(int z=8;z<48;z++)for(int x=7;x<10;x++){reserve.set(g.index(x,z));roads.set(g.index(x,z));}
    for(int x=53;x<58;x++)for(int z=5;z<15;z++){clear.clear(g.index(x,z));walk.clear(g.index(x,z));}
    for(int seed=0;seed<12;seed++){
        var p=CapitalUrbanFabric.plan(g,seed,60);assert p.houses().size()>=15:p;
        var house=new HashSet<P>();
        for(var l:p.houses()){
           for(int x=l.x();x<l.x()+l.width();x++)for(int z=l.z();z<l.z()+l.depth();z++){
              var q=new P(x,z);assert house.add(q)&&!reserve.get(g.index(q))&&clear.get(g.index(q));
           }
           assert p.narrowedLanes().contains(l.porch());
           var k=switch(l.form()){case LONG->CapitalLaneHouseBlueprint.Kind.SLIM_5X12;case SHOP->CapitalLaneHouseBlueprint.Kind.SHOP_6X10;case CORNER->CapitalLaneHouseBlueprint.Kind.CORNER_7X9;};
           var b=CapitalLaneHouseBlueprint.build(k,VillageCapitalBlueprints.Facing.valueOf(l.front().name()),l.shade());
           assert b.width()==l.width()&&b.depth()==l.depth();
           var door=b.entrances().getFirst().approach();assert new P(l.x()+door.x(),l.z()+door.z()).step(l.front()).equals(l.porch());
        }
        assert Collections.disjoint(house,p.narrowedLanes());
        var q=new ArrayDeque<P>();var seen=new HashSet<P>();
        for(var a:p.narrowedLanes())if(roads.get(g.index(a))){q.add(a);seen.add(a);}
        while(!q.isEmpty()){var a=q.removeFirst();for(var s:Side.values()){var n=a.step(s);if((p.narrowedLanes().contains(n)||(g.index(n)>=0&&roads.get(g.index(n))))&&seen.add(n))q.addLast(n);}}
        for(var l:p.houses())assert seen.contains(l.porch()):l;
    }
    System.out.println("Lot-first smoke PASS: 12 seeds, nonoverlap, streets preserved, rotated actual door and connected lane.");
 }
}
