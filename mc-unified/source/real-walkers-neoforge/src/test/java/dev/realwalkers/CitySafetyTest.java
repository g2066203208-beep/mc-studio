package dev.realwalkers;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;

public final class CitySafetyTest {
 static void expect(boolean fact){if(!fact)throw new AssertionError();}
 public static void main(String[] args){
  var state=new CitySafety();long now=120;
  for(int i=0;i<4;i++){
   var id=new UUID(0,i+1);expect(CitySafety.roomFor(state,"realm_001",id));
   state.put(new CitySafety.Case(id,"realm_001",CitySafety.Crime.THEFT,id,null,null,new BlockPos(2,3,4),now,
       CitySafety.Stage.UNKNOWN,false));
  }
  expect(!CitySafety.roomFor(state,"realm_001",UUID.randomUUID()));
  expect(CitySafety.roomFor(state,"realm_002",UUID.randomUUID()));
  expect(!CitySafety.roomFor(state,"realm_002",new UUID(0,1)));
  var key=state.cases.keySet().iterator().next();var c=state.cases.get(key);
  state.put(c.resolve(CitySafety.Stage.JAILED,true));
  var saved=CitySafety.load(state.save(new CompoundTag(),null),null);
  expect(saved.cases.equals(state.cases)&&saved.cases.get(key).recovered());
  var cells=new CivicCell();
  for(var dir:Direction.Plane.HORIZONTAL){
   var a=new CivicCell.Cell(new BlockPos(100,40,-39),dir);
   expect(a.outside().subtract(a.door()).equals(dir.getNormal()));
   expect(a.inside().equals(a.door().relative(dir.getOpposite(),2)));
   expect(a.outside().distManhattan(a.inside())==3);
   cells.cells.put("realm_"+dir.getName(),a);
  }
  cells.active.put("realm_north",new CivicCell.Intake(new UUID(1,2),new UUID(2,3),"realm_north",CivicCell.Phase.HELD,720));
  var jail=CivicCell.load(cells.save(new CompoundTag(),null),null);
  expect(jail.cells.equals(cells.cells)&&jail.active.equals(cells.active));
  int[] count=new int[4];
  for(int i=1;i<13001;i++){var profile=CitySafety.disposition(new UUID(0,i));count[profile==null?3:profile.ordinal()]++;}
  expect(count[0]==1000&&count[1]==1000&&count[2]==1000&&count[3]==10000);
  System.out.println("PASS town case caps; no double suspect assignment; evidence and jail snapshots; all four orientations; rare offender roles");
 }
}
