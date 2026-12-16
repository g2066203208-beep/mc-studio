package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

public final class CapitalGuildMarketSmoke {
    private static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        Set<String> states=new TreeSet<>();
        for(var f:Facing.values()){
            var b=CapitalGuildMarketBlueprint.build(f);
            check(b.width()==32&&b.depth()==32&&b.height()==21,"four-chunk tall footprint");
            var m=new HashMap<Pos,String>();
            for(var c:b.cells()){
                var p=c.pos();
                check(p.x()>=0&&p.z()>=0&&p.x()<32&&p.z()<32&&p.y()>=0&&p.y()<21,"confined");
                check(m.put(p,c.blockState())==null,"duplicate");
                check(c.blockState().startsWith("minecraft:")&&!c.blockState().endsWith(":air"),"only additive native states");
                states.add(c.blockState());
            }
            check(b.entrances().size()==3,"real three entrances");
            for(var e:b.entrances()){
                var p=e.lowerDoor();var a=e.approach();
                check(e.facing()==f&&m.get(p).contains("_door[facing="+f.key()),"door orientation");
                check(m.get(p).endsWith("half=lower]")&&m.get(new Pos(p.x(),p.y()+1,p.z())).endsWith("half=upper]"),"both halves");
                int dx=Integer.signum(p.x()-a.x()),dz=Integer.signum(p.z()-a.z());
                for(int x=a.x(),z=a.z();x!=p.x()||z!=p.z();x+=dx,z+=dz){
                    check(m.containsKey(new Pos(x,0,z)),"paved route");
                    check(!m.containsKey(new Pos(x,1,z))&&!m.containsKey(new Pos(x,2,z)),"clear approach");
                }
                Pos inside=new Pos(p.x()+dx,1,p.z()+dz);
                check(!m.containsKey(inside)&&!m.containsKey(new Pos(inside.x(),2,inside.z())),"clear inside");
            }
            long counters=m.entrySet().stream().filter(a->a.getValue().startsWith("minecraft:barrel")).count();
            long roof=m.entrySet().stream().filter(a->a.getKey().y()>13&&a.getValue().startsWith("minecraft:dark_oak_stairs")).count();
            check(counters>=16&&roof>=180,"functional counters and great gable");
            System.out.println(f+" "+m.size()+" placements; "+counters+" barrels/counters; "+roof+" tall gable stairs");
        }
        if(args.length>0)states.forEach(System.out::println);
    }
}
