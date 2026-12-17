package dev.realwalkers;

/** Balance units are Minecraft ticks and fictional charge units only. */
public final class ArcadeEnergyRules {
 public enum Frame{
  NEON(12,1,10,0,20,4.0f,1,19),
  ECHO(8,2,18,0,11,2.4f,3,28),
  BEACON(22,1,6,0,18,2.8f,1,18),
  LONG_NIGHT(6,2,23,19,28,11f,1,34);
  public final int capacity,energy,interval,windup,reach,arcs,heat;
  public final float impact;
  Frame(int cap,int energy,int interval,int windup,int reach,float impact,int arcs,int heat){
   this.capacity=cap;this.energy=energy;this.interval=interval;this.windup=windup;this.reach=reach;this.impact=impact;this.arcs=arcs;this.heat=heat;
  }
 }
 public enum Module{NONE,CAPACITOR,COOLER,VISOR}
 public enum Outcome{FIRED,EMPTY,OVERHEATED}
 public record Shot(Outcome state,int remaining,int heat,int lock){}
 private ArcadeEnergyRules(){}
 public static int capacity(Frame f,Module m){return f.capacity+(m==Module.CAPACITOR?4:0);}
 public static int recovery(int heat,long ticks,Module m){
  if(ticks<=0)return Math.clamp(heat,0,100);
  return Math.max(0,Math.clamp(heat,0,100)-(int)Math.min(100,ticks/(m==Module.COOLER?1:3)));
 }
 public static Shot fire(Frame f,Module m,int value,int temp){
  int charge=Math.clamp(value,0,capacity(f,m));int heat=Math.clamp(temp,0,100);
  if(charge<f.energy)return new Shot(Outcome.EMPTY,charge,heat,8);
  if(heat+f.heat>100)return new Shot(Outcome.OVERHEATED,charge,heat,m==Module.COOLER?22:38);
  return new Shot(Outcome.FIRED,charge-f.energy,heat+f.heat,f.interval);
 }
 public static double fan(Frame f,Module m){return f==Frame.ECHO?(m==Module.VISOR?.075:.135):(m==Module.VISOR?0:.012);}
}
