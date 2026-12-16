package dev.realwalkers.territory;

import java.util.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

public final class CapitalPalaceBlueprintSmoke{
    public static void main(String[] args){
        int n=0;
        for(Facing f:Facing.values()){
            var p=CapitalPalaceBlueprint.build(f);
            check(p.width()==48&&p.depth()==48,"plot");
            var cells=new HashMap<Pos,String>();
            for(var c:p.cells()){
                var q=c.pos();
                check(q.x()>=0&&q.z()>=0&&q.x()<48&&q.z()<48,"bounds");
                check(cells.put(q,c.blockState())==null,"duplicate");
            }
            check(p.entrances().size()==4,"doors");
            for(var e:p.entrances()){
                var q=e.lowerDoor();var a=e.approach();
                String head=cells.get(new Pos(q.x(),2,q.z()));
                check(cells.get(q).contains("_door[facing="+f.key())&&head.endsWith("half=upper]"),"door state");
                int sx=Integer.signum(q.x()-a.x()),sz=Integer.signum(q.z()-a.z());
                for(int x=a.x(),z=a.z();x!=q.x()||z!=q.z();x+=sx,z+=sz)
                    for(int y=1;y<=2;y++)check("minecraft:air".equals(cells.get(new Pos(x,y,z))),"approach "+f);
            }
            check(cells.values().stream().filter(s->s.equals("minecraft:bricks")).count()>120,"forecourt");
            check(cells.values().stream().filter(s->s.startsWith("minecraft:lightning_rod")).count()==3,"turrets");
            check(cells.values().stream().anyMatch(s->s.contains("smoker"))&&cells.values().stream().anyMatch(s->s.contains("bookshelf")),"wing functions");
            n+=cells.size();
        }
        System.out.println("PALACE_PASS variants=4 unique_cells="+n+" towers_each=3");
    }
    static void check(boolean pass,String what){if(!pass)throw new AssertionError(what);}
}
