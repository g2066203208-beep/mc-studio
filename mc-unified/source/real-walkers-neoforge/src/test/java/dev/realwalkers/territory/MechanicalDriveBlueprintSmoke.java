package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.MechanicalDriveBlueprint.*;
class MechanicalDriveBlueprintSmoke { public static void main(String...a){
 for(var f:Facing.values()){
  var k=build(f);var map=new HashMap<Pos,String>();for(var c:k.structure()){assert map.put(c.pos(),c.state())==null;assert c.pos().x()>=0&&c.pos().x()<k.width()&&c.pos().z()>=0&&c.pos().z()<k.depth();}
  assert !map.containsKey(k.lastWater().pos())&&k.lastWater().state().contains("level=0");
  assert map.get(k.flowProbe()).equals("minecraft:air");
  var p=k.wheel();assert map.get(p).contains("facing=up");assert map.get(new Pos(p.x(),p.y()+1,p.z())).contains("axis=y");
  assert map.get(new Pos(p.x(),p.y()+2,p.z())).equals("create:millstone");
  assert map.get(k.entrance()).equals("minecraft:air");
 }
 System.out.println("MechanicalDriveBlueprint 4 rotations PASS");
} }
