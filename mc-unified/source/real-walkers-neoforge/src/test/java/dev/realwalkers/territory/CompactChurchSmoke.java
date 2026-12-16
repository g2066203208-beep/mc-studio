package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;
public final class CompactChurchSmoke {
 static void need(boolean t,String a){if(!t)throw new AssertionError(a);}
 public static void main(String[] args){
  for(Facing f:Facing.values()){
   var b=CapitalCarriageLandmarks.compactGothicChurch(f);var m=new HashMap<Pos,String>();
   need(b.width()==16&&b.depth()==16&&b.height()==26,"one-chunk");
   for(var c:b.cells()){var p=c.pos();need(p.x()>=0&&p.x()<16&&p.z()>=0&&p.z()<16&&p.y()>=0&&p.y()<26,"bounds");
    need(m.put(p,c.blockState())==null&&!c.blockState().equals("minecraft:air"),"safe additive");}
   var e=b.entrances().getFirst();var door=e.lowerDoor();var a=e.approach();
   int dx=Integer.signum(door.x()-a.x()),dz=Integer.signum(door.z()-a.z());
   need(m.get(door).contains("facing="+f.key())&&m.get(new Pos(door.x(),2,door.z())).endsWith("half=upper]"),"native door");
   for(int t=0;t<13;t++){
    int x=a.x()+t*dx,z=a.z()+t*dz;
    need(m.containsKey(new Pos(x,0,z)),"floor");
    if(t==2||t==12)continue;
    need(m.get(new Pos(x,1,z))==null&&m.get(new Pos(x,2,z))==null,"open nave axis "+t);
   }
   need(b.cells().stream().anyMatch(c->c.blockState().startsWith("minecraft:bell[")),"bell");
   need(b.cells().stream().filter(c->c.blockState().endsWith("_stained_glass")).count()>35,"glazing");
   System.out.println(f+" "+b.width()+"x"+b.depth()+"x"+b.height()+" "+b.cells().size());
  }
 }
}
