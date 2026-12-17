package dev.realwalkers;
import java.util.*;
import static dev.realwalkers.ArcaneCurves.*;
public final class ArcaneCurvesTest{
 public static void main(String[] args){
  int points=0;
  var unique=new HashSet<List<V>>();
  for(var s:Shape.values()){
   var p=path(s);if(p.size()!=SAMPLES||!unique.add(p))throw new AssertionError(s);
   for(var v:p){
    if(!Double.isFinite(v.x())||!Double.isFinite(v.y())||!Double.isFinite(v.z())||v.length()>1.001)throw new AssertionError(s);
    points++;
   }
   var distinct=new HashSet<>(p);if(distinct.size()<90)throw new AssertionError("degenerate "+s);
  }
  if(combinations()!=1296)throw new AssertionError(combinations());
  for(var t:Tempo.values())for(int f=0;f<frameCount(t);f++){
   int i=progress(t,f);if(i<0||i>=SAMPLES)throw new AssertionError();
  }
  if(progress(Tempo.COUNTER,frameCount(Tempo.COUNTER)-1)!=0||pulseWindow(Tempo.PULSE,11)||!pulseWindow(Tempo.PULSE,20))throw new AssertionError();
  System.out.println("GODONE_ARCANA_PASS spell_combinations="+combinations()+" curves="+unique.size()+" finite_points="+points);
 }
}
