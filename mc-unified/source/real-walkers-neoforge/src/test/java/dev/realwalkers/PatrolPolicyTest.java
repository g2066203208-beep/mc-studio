package dev.realwalkers;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
final class PatrolPolicyTest {
 public static void main(String[] args){
  for(int t=-48000;t<48000;t++){
   int wrapped=Math.floorMod(t,24000),want=wrapped>=12000&&wrapped<23000?1:0;
   if(CityPatrols.shift(t)!=want)throw new AssertionError(t);
  }
  var a=new BlockPos(197,62,-348);
  if(CityPatrols.sector(a,a.offset(1,0,1))!=0||CityPatrols.sector(a,a.offset(-1,0,1))!=1
      ||CityPatrols.sector(a,a.offset(-1,0,-1))!=2||CityPatrols.sector(a,a.offset(1,0,-1))!=3)throw new AssertionError();
  var offsets=List.of(a,a.offset(8,0,8),a.offset(-8,0,8),a.offset(-8,0,-8),a.offset(8,0,-8));
  if(!CityPatrols.calculatedRoute(a,offsets).equals(offsets))throw new AssertionError();
  var b=a.offset(-200000,5,330000);var moved=offsets.stream().map(o->o.subtract(a).offset(b)).toList();
  if(!CityPatrols.calculatedRoute(b,moved).equals(moved))throw new AssertionError();
  var db=new CityPatrols();var team=new CityPatrols.Town();team.route=moved;team.roster.add(UUID.randomUUID());team.roster.add(UUID.randomUUID());
  db.towns.put("world_territory",team);
  var restored=CityPatrols.load(db.save(new CompoundTag(),null),null).towns.get("world_territory");
  if(!restored.roster.equals(team.roster)||!restored.route.equals(moved))throw new AssertionError();
  System.out.println("PASS 96000 schedule ticks; translated travel points; distinct membership; NBT round-trip");
 }
}
