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
  var part=NpcPerformance.Part.values();long[] tracks=new long[7];
  var a=NpcPerformance.Action.values();var m=NpcPerformance.Mood.values();
  int checked=0;
  for(int round=0;round<200;round++){
   long t=at+round*100;long[] schedule=new long[7];
   for(int k=0;k<7;k++)schedule[k]=NpcPerformance.pack(NpcPerformance.code(a[(round+k*3)%a.length],m[(round+k)%m.length],(round+k)%10),t+k);
   for(int phase=0;phase<96;phase+=3){
    var composite=NpcPerformance.mix(0,schedule,t+phase,.25f);
    for(int k=0;k<7;k++){
     long v=schedule[k];var own=NpcPerformance.sample(NpcPerformance.unpack(v),phase-k+.25f);
     if(!java.util.Arrays.equals(channel(composite,part[k]),channel(own,part[k])))throw new AssertionError("crosstalk "+k+" "+phase);
     checked++;
    }
   }
  }
  if(!NpcPerformance.mix(0,tracks,at,0).equals(NpcPerformance.sample(0,0)))throw new AssertionError("rest");
  System.out.println("GODONE_NPC_MIXER_PASS independent_channel_samples="+checked+" tracks=7");
  System.out.println("GODONE_NPC_POSE_PASS unique_sequences="+seen.size()+" checked_frames="+frames+" actions=20 moods=5 rhythms=10");
 }
 static float[] channel(NpcPerformance.Pose s,NpcPerformance.Part p){
  return switch(p){
   case HEAD->new float[]{s.headX(),s.headY(),s.headZ()};
   case FACE->new float[]{s.mouth(),s.brow()};
   case BODY->new float[]{s.bodyX(),s.bodyY(),s.bodyZ()};
   case RIGHT_ARM->new float[]{s.rightX(),s.rightY(),s.rightZ()};
   case LEFT_ARM->new float[]{s.leftX(),s.leftY(),s.leftZ()};
   case RIGHT_LEG->new float[]{s.rightLegX(),s.rightLegZ()};
   case LEFT_LEG->new float[]{s.leftLegX(),s.leftLegZ()};
  };
 }
}
