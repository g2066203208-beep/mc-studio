package dev.realwalkers;

import java.util.HashSet;

public final class NpcPerformanceTest {
 public static void main(String[] args){
  var seen=new HashSet<String>();
  var codes=new HashSet<Integer>();long at=18499000;int frames=0;
  for(var a:NpcPerformance.Action.values())for(var m:NpcPerformance.Mood.values())for(int i=0;i<10;i++){
   int id=NpcPerformance.code(a,m,i);int duration=NpcPerformance.duration(id);
   if(!codes.add(id)||NpcPerformance.action(id)!=a||NpcPerformance.mood(id)!=m)throw new AssertionError(id);
   long packed=NpcPerformance.pack(id,at);
   if(NpcPerformance.unpack(packed)!=id||NpcPerformance.start(packed)!=at)throw new AssertionError(packed);
   var trace=new StringBuilder();var neutral=NpcPerformance.sample(id,-1);
   if(!neutral.equals(NpcPerformance.sample(id,0))||!neutral.equals(NpcPerformance.sample(id,duration)))throw new AssertionError("edge "+id);
   for(int j=0;j<duration;j++){
    var p=NpcPerformance.sample(id,j);
    if(!Float.isFinite(p.headX())||!Float.isFinite(p.rightX())||Math.abs(p.rightX())>1.25||Math.abs(p.leftX())>1.25)throw new AssertionError("pose "+id);
    trace.append(p);frames++;
   }
   if(!seen.add(trace.toString()))throw new AssertionError("duplicate "+id);
  }
  if(seen.size()!=1000||NpcPerformance.COUNT!=1000)throw new AssertionError(seen.size());
  System.out.println("GODONE_NPC_POSE_PASS unique_sequences="+seen.size()+" checked_frames="+frames+" actions=20 moods=5 rhythms=10");
 }
}
