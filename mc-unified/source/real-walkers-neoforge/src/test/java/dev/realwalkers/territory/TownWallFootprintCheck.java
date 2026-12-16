package dev.realwalkers.territory;
import java.util.*;
class TownWallFootprintCheck {
    static void check(boolean pass){if(!pass)throw new AssertionError();}
    public static void main(String[] args){
        List<String> outline=List.of("0 0 16 0","16 0 32 0","0 16 16 16","16 16 32 16","0 0 0 16","32 0 32 16");
        var town=TerritoryMapGeometry.fromOutlines(Map.of("starter",outline));
        var g=new TownWallFootprint.Gate(31,8,9,true);
        var open=TownWallFootprint.plan(town,"starter",TownWallFootprint.Profile.STARTER_WOOD_STONE,List.of(g));
        var closed=TownWallFootprint.plan(town,"starter",TownWallFootprint.Profile.STARTER_WOOD_STONE,List.of());
        var industry=TownWallFootprint.plan(town,"starter",TownWallFootprint.Profile.MECHANICAL_INDUSTRIAL,List.of());
        check(closed.size()==252);
        check(open.stream().allMatch(p->!g.intersects(p.x(),p.z())));
        check(closed.size()-open.size()==33);
        check(open.stream().noneMatch(p->p.x()==15&&p.z()==8));
        check(open.stream().allMatch(p->"starter".equals(town.ownerAtBlock(p.x(),p.z()))));
        check(industry.stream().anyMatch(p->p.height()==8));
        check(closed.stream().anyMatch(p->p.height()==6&&p.pier()));
        check(closed.stream().map(p->p.x()+":"+p.z()).distinct().count()==closed.size());
        check(TownWallFootprint.plan(town,"unknown",TownWallFootprint.Profile.STARTER_WOOD_STONE,List.of()).isEmpty());
        System.out.println("9 wall footprint assertions passed");
    }
}
