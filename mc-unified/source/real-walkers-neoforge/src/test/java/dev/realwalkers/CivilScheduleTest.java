package dev.realwalkers;
import java.util.*;
import net.minecraft.core.BlockPos;
final class CivilScheduleTest {
 public static void main(String[] args){
  int count=0;var phases=EnumSet.noneOf(TownCivilLife.Activity.class);
  for(int shift:new int[]{0,1,53,399}){
   for(int t=-24000;t<48000;t++){
    var phase=TownCivilLife.activity(t,shift);phases.add(phase);
    if(phase!=TownCivilLife.activity(t-24000,shift)||phase!=TownCivilLife.activity(t-shift,0))throw new AssertionError(phase);
    count++;
   }
  }
  if(phases.size()!=6)throw new AssertionError(phases);
  for(int i=-900;i<900;i++){
   var origin=new BlockPos(-19327,61,16515);var other=new BlockPos(944,100,-744);
   var a=TownCivilLife.offsets(origin,i);var b=TownCivilLife.offsets(other,i);
   if(a.size()!=16||new HashSet<>(a).size()!=16)throw new AssertionError(i);
   for(int j=0;j<a.size();j++)if(!a.get(j).subtract(origin).equals(b.get(j).subtract(other))||a.get(j).distManhattan(origin)>22||a.get(j).getY()!=origin.getY())throw new AssertionError(i);
  }
  System.out.println("PASS "+count+" phase cases / 1,800 translated dynamic point sets");
 }
}
