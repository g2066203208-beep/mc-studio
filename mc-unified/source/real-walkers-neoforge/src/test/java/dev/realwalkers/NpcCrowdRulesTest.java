package dev.realwalkers;

import java.util.HashSet;

public final class NpcCrowdRulesTest{
 public static void main(String[] args){
  int checked=0;
  for(var kind:NpcCrowdRules.Kind.values()){
   for(boolean routeX:new boolean[]{true,false}){
    var found=new HashSet<Integer>();
    for(int x=-24;x<=24;x++)for(int z=-24;z<=24;z++){
     if(NpcCrowdRules.standing(kind,x,z,routeX)){
      if(Math.abs(routeX?z:x)<2||x*x+z*z<kind.inner*kind.inner||x*x+z*z>kind.outer*kind.outer)throw new AssertionError("blocked aisle");
      found.add(NpcCrowdRules.sector(x,z));
     }
     checked++;
    }
    if(found.size()!=8)throw new AssertionError("biased coverage");
   }
   for(int occupied=0;occupied<15;occupied++)for(int sector=0;sector<4;sector++)for(int total=0;total<40;total++){
    boolean permitted=occupied<kind.cap&&sector<2&&total<36;
    if(NpcCrowdRules.canReserve(occupied,sector,total,kind)!=permitted)throw new AssertionError("crowd capacity");
    checked++;
   }
   if(NpcCrowdRules.reaches(kind,64,false)||!NpcCrowdRules.reaches(kind,64,true)||NpcCrowdRules.reaches(kind,10000,true))throw new AssertionError("notice radius");
  }
  System.out.println("GODONE_NPC_CROWD_RULES_PASS scenarios="+checked);
 }
}
