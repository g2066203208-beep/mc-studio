package dev.realwalkers.worldgen;

public final class ClaimTerrainBlendCheck {
 public static void main(String[] args){
  for(int natural=-53;natural<=203;natural++){
   int interval=ClaimTerrainBlend.EDGE_BLEND;
   int previous=75,step=0;
   for(int d=0;d<=interval;d++){
    int y=ClaimTerrainBlend.soften(natural,75,d,interval);
    need(Math.abs(y-previous)<=3,"per-step transition");
    need(Math.abs(y-natural)<=Math.abs(previous-natural),"monotone transition");
    need(Math.abs(ClaimTerrainBlend.garden(natural,75,d)-75)<=Math.min(12,(d+1)/2),"park breaks street grade");
    if(d==0)need(y==75,"height mismatch under outer wall");
    if(d==interval)need(y==natural,"outer landscape changed");
    previous=y;
   }
   previous=75;
   for(int d=1;d<=48;d++){
    int y=ClaimTerrainBlend.driveway(75,natural,d);
    if(y!=previous){need(d-step>=4,"driveway too steep");step=d;}
    need(d>8||y==75,"gate threshold not flat");
    previous=y;
   }
  }
  System.out.println("CLAIM_TERRAIN_PASS profiles=257 edgeBlend=64 stepAtMost3=true drivewayStepAtLeast4=true");
 }
 static void need(boolean b,String m){if(!b)throw new AssertionError(m);}
}
