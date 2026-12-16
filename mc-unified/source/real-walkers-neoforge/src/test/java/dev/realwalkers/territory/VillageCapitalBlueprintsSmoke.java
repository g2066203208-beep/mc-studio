package dev.realwalkers.territory;

import java.util.HashMap;
import java.util.List;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

public final class VillageCapitalBlueprintsSmoke {
    private static void need(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    public static void main(String[] args) {
        int count=0,cells=0;
        for(Type type:Type.values()){
            var north=build(type,Facing.NORTH);
            need(!north.entrances().isEmpty(),type+" no entrance");
            for(Facing face:Facing.values()){
                var b=build(type,face);count++;cells+=b.cells().size();
                int expectedW=face.ordinal()%2==0?north.width():north.depth();
                int expectedD=face.ordinal()%2==0?north.depth():north.width();
                need(b.width()==expectedW&&b.depth()==expectedD,"bad rotated plot size "+type+" "+face);
                need(b.width()%16==0&&b.depth()%16==0,"bad module grid size");
                var map=new HashMap<Pos,String>();
                for(var c:b.cells()){
                    var p=c.pos();
                    need(p.x()>=0&&p.x()<b.width()&&p.z()>=0&&p.z()<b.depth()&&p.y()>=0&&p.y()<b.height(),"footprint violation "+type+" "+p);
                    need(map.put(p,c.blockState())==null,"duplicate edit "+p);
                }
                for(var d:b.entrances()){
                    var p=d.lowerDoor();var a=d.approach();
                    need(d.facing()==face,"metadata heading");
                    var block=map.get(p);
                    if(type!=Type.MARKET){
                        need(block!=null&&block.contains("_door[facing="+face.key())&&block.endsWith("half=lower]"),"bad lower door "+type+" "+face+" "+block);
                        var upper=map.get(new Pos(p.x(),p.y()+1,p.z()));
                        need(upper!=null&&upper.contains("_door[facing="+face.key())&&upper.endsWith("half=upper]"),"bad upper door "+type);
                    }else need("minecraft:air".equals(block),"market arch should be open");
                    int dx=Integer.signum(p.x()-a.x()),dz=Integer.signum(p.z()-a.z());
                    need(switch(face){
                        case NORTH->a.z()==0&&dx==0&&dz==1;
                        case SOUTH->a.z()==b.depth()-1&&dx==0&&dz==-1;
                        case EAST->a.x()==b.width()-1&&dx==-1&&dz==0;
                        case WEST->a.x()==0&&dx==1&&dz==0;
                    },"wrong entry side "+type+" "+face);
                    for(int xx=a.x(),zz=a.z();xx!=p.x()||zz!=p.z();xx+=dx,zz+=dz)
                        for(int yy=1;yy<=2;yy++)
                            need("minecraft:air".equals(map.get(new Pos(xx,yy,zz))),"blocked approach "+type+" "+face);
                }
                if(!List.of(Type.MARKET,Type.FARM,Type.WAREHOUSE,Type.SHRINE).contains(type))
                    need(map.entrySet().stream().anyMatch(x->x.getKey().y()==4&&x.getValue().contains("spruce_stairs")),"inside stairs missing");
            }
        }
        System.out.println("CAPITAL_BLUEPRINT_SMOKE PASS variants="+count+" placed_cells="+cells+" rotated_doors_and_clear_approaches=true");
    }
}
