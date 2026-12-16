package dev.realwalkers.territory;

import java.util.HashMap;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;

public final class CapitalBathCourtyardSmoke {
    public static void main(String[] args){
        for(var f:Facing.values()){
            var b=CapitalBathCourtyard.build(f);var m=new HashMap<Pos,String>();
            for(var c:b.cells()){
                var p=c.pos();need(p.x()>=0&&p.x()<16&&p.z()>=0&&p.z()<16&&p.y()>=0&&p.y()<b.height(),"bounds");
                need(m.put(p,c.blockState())==null,"duplicate");
            }
            int water=0,wetSteps=0;
            for(var e:m.entrySet())if(e.getValue().startsWith("minecraft:water")||e.getValue().contains("waterlogged=true")){
                var p=e.getKey();water++;
                if(e.getValue().contains("waterlogged=true"))wetSteps++;
                need(p.y()==1&&!m.getOrDefault(new Pos(p.x(),0,p.z()),"minecraft:air").equals("minecraft:air"),"water has no bottom");
                for(int[] d:new int[][]{{0,1},{1,0},{0,-1},{-1,0}}){
                    var next=m.getOrDefault(new Pos(p.x()+d[0],1,p.z()+d[1]),"minecraft:air");
                    need(!next.equals("minecraft:air"),"lateral hole "+f+" "+p);
                }
            }
            need(water>=30&&wetSteps==2,"spring pools or actual steps missing");
            var e=b.entrances().getFirst();var p=e.lowerDoor();var a=e.approach();
            int dx=Integer.signum(p.x()-a.x()),dz=Integer.signum(p.z()-a.z());
            for(int x=a.x(),z=a.z();x!=p.x()||z!=p.z();x+=dx,z+=dz)
                for(int y=1;y<=2;y++)need("minecraft:air".equals(m.get(new Pos(x,y,z))),"gate corridor");
            System.out.println(f+" bath_voxels="+m.size()+" contained_water_or_steps="+water);
        }
    }
    static void need(boolean ok,String s){if(!ok)throw new AssertionError(s);}
}
