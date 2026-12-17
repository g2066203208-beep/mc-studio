package dev.realwalkers;
import java.util.*;
public class LifeSquadRulesTest {
 public static void main(String[] args){
  int n=0;
  for(int count=0;count<=5;count++)for(boolean prior:new boolean[]{false,true})for(boolean inOther:new boolean[]{false,true}){
   UUID host=new UUID(0,1),candidate=new UUID(0,2);Set<UUID> team=new HashSet<>(),other=new HashSet<>();
   for(int i=0;i<count;i++)team.add(new UUID(1,i));
   if(prior)team.add(candidate);if(inOther)other.add(candidate);
   boolean expected=count<5&&!prior&&!inOther;
   if(LifeSquadRules.canJoin(host,candidate,team,other)!=expected)throw new AssertionError("membership");
   if(LifeSquadRules.canJoin(host,host,team,other))throw new AssertionError("host double entry");n+=2;
  }
  for(boolean evening:new boolean[]{false,true})for(boolean free:new boolean[]{false,true})
   for(long now=0;now<=250;now++)for(long already:new long[]{-1,0,100}){
    boolean expected=evening&&free&&now<245&&(already<0||now<already+240);
    if(LifeSquadRules.mayVisit(evening,free,now,245,already)!=expected)throw new AssertionError("appointment");n++;
   }
  var spots=new HashSet<String>();
  for(int i=0;i<5;i++)if(!spots.add(Arrays.toString(LifeSquadRules.slot(i))))throw new AssertionError("overlapping slots");else n++;
  for(int fatigue=0;fatigue<=100;fatigue++)for(var effort:LifeSquadRules.Effort.values()){
   int next=LifeSquadRules.fatigue(fatigue,effort);
   if(next<0||next>100)throw new AssertionError("fatigue not bounded");
   if((effort==LifeSquadRules.Effort.REST||effort==LifeSquadRules.Effort.SLEEP)?next>fatigue:next<fatigue)throw new AssertionError("fatigue direction");n+=2;
  }
  for(int f=0;f<=100;f++)for(boolean healing:new boolean[]{false,true}){
   if(LifeSquadRules.needsRest(f,healing)!=(healing?f>35:f>=75))throw new AssertionError("rest hysteresis");n++;
  }
  for(int offset=-8;offset<=8;offset++)for(long week=-4;week<=4;week++)for(boolean shifts:new boolean[]{false,true}){
   int days=0;for(int j=0;j<7;j++)if(LifeSquadRules.workday(7*week+j,shifts,offset))days++;
   if(days!=5)throw new AssertionError("work/rest week");n++;
  }
  for(long tick=1188;tick<=1212;tick++)for(int id=0;id<3;id++){
   UUID npc=new UUID(3,2);UUID offer=id==0?null:id==1?new UUID(3,1):npc;
   if(LifeSquadRules.offerMatches(offer,npc,1200,tick)!=(id==2&&tick<1200))throw new AssertionError("offer scope or expiry");n++;
  }
  System.out.println("GODONE_LIFE_SQUAD "+n+" assertions passed");
 }
}
