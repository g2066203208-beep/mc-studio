package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

public final class CapitalPalaceInfillSmoke{
    private static void need(boolean b,String reason){if(!b)throw new AssertionError(reason);}
    public static void main(String[] args){
        for(var face:Facing.values()){
            var base=CapitalPalaceBlueprint.build(face);
            var o=CapitalPalaceInfill.build(face);
            need(o.width()==48&&o.depth()==48&&o.height()>=base.height(),"plot");
            need(o.entrances().equals(base.entrances()),"metadata changed");
            var old=new HashMap<Pos,String>();for(var c:base.cells())old.put(c.pos(),c.blockState());
            var changes=new HashMap<Pos,String>();
            for(var c:o.cells()){
                var p=c.pos();
                need(p.x()>=0&&p.x()<48&&p.z()>=0&&p.z()<48&&p.y()>=0&&p.y()<o.height(),"out of footprint");
                need(changes.put(p,c.blockState())==null,"duplicate pos");
                need(!old.getOrDefault(p,"").startsWith("minecraft:water"),"pool overwrite "+p);
            }
            for(var e:o.entrances()){
                var x=e.lowerDoor();var a=e.approach();
                need(!changes.containsKey(x)&&!changes.containsKey(new Pos(x.x(),2,x.z())),"door overwritten");
                int dx=Integer.signum(x.x()-a.x()),dz=Integer.signum(x.z()-a.z());
                for(int i=a.x(),k=a.z();i!=x.x()||k!=x.z();i+=dx,k+=dz)
                    for(int j=1;j<=2;j++)need(changes.getOrDefault(new Pos(i,j,k),"minecraft:air").equals("minecraft:air"),"approach obstructed");
            }
            need(o.cells().stream().filter(c->c.blockState().contains("spruce_door[facing="+face.key())).count()==4,"new doors don't rotate");
            need(o.cells().stream().anyMatch(c->c.blockState().contains("bookshelf"))&&o.cells().stream().anyMatch(c->c.blockState().contains("barrel")),"empty lodges");
            System.out.println(face+" overlay="+o.cells().size()+" entrances="+o.entrances().size()+" pools_and_walk_clear");
        }
    }
}
