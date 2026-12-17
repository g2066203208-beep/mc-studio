package dev.realwalkers;
import java.util.*;
final class LifeSquadRules {
 static final int MAX_NPCS=5;
 static final long MAX_WAIT=24_000, VISIT_TIME=240;
 static boolean canJoin(UUID host,UUID member,Set<UUID> roster,Set<UUID> occupied){
  return host!=null&&member!=null&&!host.equals(member)&&roster.size()<MAX_NPCS&&!roster.contains(member)&&!occupied.contains(member);
 }
 static boolean mayVisit(boolean evening, boolean available,long now,long closes,long arrived){
  return evening&&available&&now<closes&&(arrived<0||now-arrived<VISIT_TIME);
 }
 static int[] slot(int index){
  return switch(index){case 0->new int[]{-2,0};case 1->new int[]{2,0};case 2->new int[]{0,-2};case 3->new int[]{0,2};default->new int[]{2,2};};
 }
 private LifeSquadRules(){}
}
