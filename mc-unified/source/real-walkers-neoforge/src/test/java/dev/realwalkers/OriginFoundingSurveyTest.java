package dev.realwalkers;
import java.util.*;
import net.minecraft.world.level.ChunkPos;
public final class OriginFoundingSurveyTest{
 public static void main(String[] args){
  var one=new ChunkPos(442,22);var two=new ChunkPos(-855,177);var visited=new HashSet<ChunkPos>();
  if(!GodoneOriginFounding.neighborhood(one,0,5).equals(one))throw new AssertionError("origin first");
  for(int i=0;i<5760;i++){
   var a=GodoneOriginFounding.neighborhood(one,i,4352);var b=GodoneOriginFounding.neighborhood(two,i,4352);
   if(a.x-one.x!=b.x-two.x||a.z-one.z!=b.z-two.z||Math.abs(a.x-one.x)>48||Math.abs(a.z-one.z)>48)throw new AssertionError(i);
   visited.add(a);
  }
  if(visited.size()<1000)throw new AssertionError(visited.size());
  System.out.println("PASS 5760 randomized fresh-founding probes independent of fixed coordinates");
 }
}
