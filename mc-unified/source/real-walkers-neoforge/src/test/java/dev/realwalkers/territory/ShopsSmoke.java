package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.VillageCapitalBlueprints.*;
public final class ShopsSmoke {
 static void need(boolean x,String why){if(!x)throw new AssertionError(why);}
 public static void main(String[] args){
  Set<String> blockIds=new TreeSet<>();
  for(Facing f:Facing.values()){
   var b=CapitalCarriageLandmarks.goldenWheat(f);
   var t=CapitalCarriageLandmarks.tallHouse(f,0);
   var v=CapitalCarriageLandmarks.tallHouse(f,1);
   need(t.height()>b.height()&&!t.cells().equals(v.cells()),"silhouette height and palette");
   for(var q:List.of(b,t,v)){
    var m=new HashMap<Pos,String>();
    need(q.width()==16&&q.depth()==16&&q.entrances().size()==1,"bounds");
    for(var c:q.cells()){
     var i=c.pos();
     need(i.x()>=0&&i.x()<16&&i.z()>=0&&i.z()<16&&i.y()>=0&&i.y()<q.height(),"voxel bounds");
     need(m.put(i,c.blockState())==null,"unique");blockIds.add(c.blockState().split("\\[")[0].substring(10));
    }
    var e=q.entrances().getFirst();var p=e.lowerDoor();var a=e.approach();
    need(m.get(p).contains("door[facing="+f.key()),"door");
    int dx=Integer.signum(p.x()-a.x()),dz=Integer.signum(p.z()-a.z());
    for(int x=a.x(),z=a.z();x!=p.x()||z!=p.z();x+=dx,z+=dz)
     need(m.containsKey(new Pos(x,0,z))&&!m.containsKey(new Pos(x,1,z))&&!m.containsKey(new Pos(x,2,z)),"paved clearance");
    need(!m.containsKey(new Pos(p.x()+dx,1,p.z()+dz)),"walk inside");
   }
   need(b.cells().stream().filter(c->c.blockState().startsWith("minecraft:smoker[")).count()==3,"three ovens");
   System.out.println(f+" bakery="+b.height()+"/"+b.cells().size()+" tall-house="+t.height()+"/"+t.cells().size());
  }
  if(args.length>0)blockIds.forEach(System.out::println);
 }
}
