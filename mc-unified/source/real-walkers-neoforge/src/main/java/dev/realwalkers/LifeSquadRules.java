package dev.realwalkers;
import java.util.*;
public final class LifeSquadRules {
 static final int MAX_NPCS=5;
 static final long MAX_WAIT=24_000, VISIT_TIME=240;
 public static final int TIRED=75, RECOVERED=35;
 public enum Effort{SLEEP,REST,WORK,WALK,FREE}
 public static int fatigue(int current,Effort effort){
  return Math.clamp(current+switch(effort){case SLEEP->-9;case REST->-5;case WORK->4;case WALK->3;case FREE->1;},0,100);
 }
 public static boolean needsRest(int fatigue,boolean already){return already?fatigue>RECOVERED:fatigue>=TIRED;}
 public static boolean workday(long day,boolean shopOrTransport,int offset){
  int weekday=(int)Math.floorMod(day,7);
  if(!shopOrTransport)return weekday<5;
  int off=Math.floorMod(offset,5);
  return weekday!=off&&weekday!=(off+2)%5;
 }
 static boolean canJoin(UUID host,UUID member,Set<UUID> roster,Set<UUID> occupied){
  return host!=null&&member!=null&&!host.equals(member)&&roster.size()<MAX_NPCS&&!roster.contains(member)&&!occupied.contains(member);
 }
 static boolean mayVisit(boolean evening, boolean available,long now,long closes,long arrived){
  return evening&&available&&now<closes&&(arrived<0||now-arrived<VISIT_TIME);
 }
 static boolean offerMatches(UUID offered,UUID actual,long until,long now){return offered!=null&&offered.equals(actual)&&now<until;}
 static int[] slot(int index){
  return switch(index){case 0->new int[]{-2,0};case 1->new int[]{2,0};case 2->new int[]{0,-2};case 3->new int[]{0,2};default->new int[]{2,2};};
 }
 private LifeSquadRules(){}
}
