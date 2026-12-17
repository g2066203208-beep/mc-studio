package dev.realwalkers;

/** Bounded crowd response; can be tested without loading a world. */
public final class NpcCrowdRules{
 public enum Kind{
  SPEECH(12,4,8,20,560), ACCIDENT(8,5,9,18,360), ARGUMENT(6,6,10,16,270), FIGHT(5,9,14,20,260);
  public final int cap,inner,outer,notice,duration;
  Kind(int cap,int inner,int outer,int notice,int duration){this.cap=cap;this.inner=inner;this.outer=outer;this.notice=notice;this.duration=duration;}
 }
 public static boolean standing(Kind kind,int dx,int dz,boolean routeX){
  int range=dx*dx+dz*dz;
  return range>=kind.inner*kind.inner&&range<=kind.outer*kind.outer&&Math.abs(routeX?dz:dx)>=2;
 }
 public static boolean reaches(Kind kind,double distanceSqr,boolean sees){return distanceSqr<=kind.notice*kind.notice&&(sees||distanceSqr<=49);}
 public static int sector(int x,int z){
  int s=(int)Math.floor((Math.atan2(z,x)+Math.PI)*4/Math.PI);return Math.floorMod(s,8);
 }
 public static boolean canReserve(int inScene,int inSector,int total,Kind kind){return inScene<kind.cap&&inSector<2&&total<36;}
 private NpcCrowdRules(){}
}
