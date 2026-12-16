package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;
public final class CapitalGreatHallBlueprintSmoke{
    public static void main(String[] args){
        for(var f:Facing.values()){
            var b=CapitalGreatHallBlueprint.build(f);
            need(b.width()==(f.ordinal()%2==0?48:32)&&b.depth()==(f.ordinal()%2==0?32:48),"plot");
            var m=new HashMap<Pos,String>();
            for(var c:b.cells()){
                var p=c.pos();need(p.x()>=0&&p.x()<b.width()&&p.z()>=0&&p.z()<b.depth()&&p.y()>=0&&p.y()<b.height(),"bounds");
                need(m.put(p,c.blockState())==null,"duplicate");
            }
            need(b.entrances().size()==3&&b.height()>=25,"landmark size");
            for(var e:b.entrances()){
                var p=e.lowerDoor();var a=e.approach();
                String prefix="minecraft:dark_oak_door[facing="+f.key();
                need(m.get(p).startsWith(prefix)&&m.get(new Pos(p.x(),2,p.z())).endsWith("half=upper]"),"door orientation");
                int dx=Integer.signum(p.x()-a.x()),dz=Integer.signum(p.z()-a.z());
                for(int x=a.x(),z=a.z();x!=p.x()||z!=p.z();x+=dx,z+=dz)
                    for(int y=1;y<=2;y++)need("minecraft:air".equals(m.get(new Pos(x,y,z))),"clear entry");
                need("minecraft:air".equals(m.get(new Pos(p.x()+dx,1,p.z()+dz))),"door does not open into hall");
            }
            need(m.values().stream().filter(x->x.startsWith("minecraft:chain")).count()==15,"vault hanging lights");
            need(m.values().stream().noneMatch(x->x.contains("minecraft:water")||x.contains("waterlogged=true")),"no fluids");
            System.out.println(f+" "+b.width()+"x"+b.depth()+"x"+b.height()+" cells="+m.size()+" entries=3");
        }
    }
    static void need(boolean t,String s){if(!t)throw new AssertionError(s);}
}
