package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;
public final class LandmarkSmoke {
 static void need(boolean ok,String why){if(!ok)throw new AssertionError(why);}
 public static void main(String[] args){
  Set<String> ids=new TreeSet<>(); for(var k:CapitalCarriageLandmarks.Kind.values())for(var f:Facing.values()){
   var b=CapitalCarriageLandmarks.build(k,f);
   var cells=new HashMap<Pos,String>();
   for(var c:b.cells()){
    var p=c.pos(); need(p.x()>=0&&p.z()>=0&&p.y()>=0&&p.x()<b.width()&&p.z()<b.depth()&&p.y()<b.height(),"footprint");
    need(cells.put(p,c.blockState())==null,"duplicate");need(!c.blockState().equals("minecraft:air"),"destructive air");
    ids.add(c.blockState().split("\\[")[0].substring(10));
   }
   need(b.entrances().size()==1,"entrance");
   var e=b.entrances().getFirst();var p=e.lowerDoor();var a=e.approach();
   need(cells.get(p).contains("_door[facing="+f.key()),"rotated door");
   int dx=Integer.signum(p.x()-a.x()),dz=Integer.signum(p.z()-a.z());
   for(int x=a.x(),z=a.z();x!=p.x()||z!=p.z();x+=dx,z+=dz)
    need(cells.containsKey(new Pos(x,0,z))&&!cells.containsKey(new Pos(x,1,z))&&!cells.containsKey(new Pos(x,2,z)),"clear front aisle");
   need(!cells.containsKey(new Pos(p.x()+dx,1,p.z()+dz)),"clear first step inside");
   need(b.cells().stream().anyMatch(c->c.blockState().startsWith("minecraft:bell[")),"functional bell");
   if(k==CapitalCarriageLandmarks.Kind.CLOCKTOWER)
    need(b.cells().stream().filter(c->c.blockState().equals("minecraft:polished_diorite")).count()>=20,"visible clock faces");
   else need(b.cells().stream().filter(c->c.blockState().endsWith("_stained_glass")).count()>20,"stained windows");
   System.out.println(k+" "+f+" "+b.width()+"x"+b.depth()+"x"+b.height()+" "+b.cells().size());
  }
  if(args.length>0)ids.forEach(System.out::println);
 }
}
