package dev.realwalkers;
import static dev.realwalkers.ArcadeEnergyRules.*;
import dev.realwalkers.ArcadeEnergyRules.Module;
public final class ArcadeEnergyRulesTest {
 public static void main(String[] args){
  int total=0;
  for(var f:Frame.values())for(var m:Module.values())for(int ammo=-2;ammo<=capacity(f,m)+2;ammo++)for(int temp=0;temp<=100;temp++){
   int a=Math.clamp(ammo,0,capacity(f,m));var shot=fire(f,m,ammo,temp);
   if(shot.remaining()<0||shot.remaining()>capacity(f,m)||shot.heat()>100||shot.lock()<1)throw new AssertionError();
   if(a<f.energy&&shot.state()!=Outcome.EMPTY)throw new AssertionError();
   if(a>=f.energy&&temp+f.heat>100&&shot.state()!=Outcome.OVERHEATED)throw new AssertionError();
   if(shot.state()==Outcome.FIRED&&(shot.remaining()!=a-f.energy||shot.heat()<=temp))throw new AssertionError();
   if(shot.state()!=Outcome.FIRED&&shot.remaining()!=a)throw new AssertionError();
   total++;
  }
  if(recovery(80,80,Module.COOLER)!=0||recovery(80,80,Module.NONE)!=54||fan(Frame.ECHO,Module.VISOR)>=fan(Frame.ECHO,Module.NONE))
   throw new AssertionError("module wiring");
  System.out.println("GODONE_ARCADE_ENERGY_PASS cases="+total);
 }
}
