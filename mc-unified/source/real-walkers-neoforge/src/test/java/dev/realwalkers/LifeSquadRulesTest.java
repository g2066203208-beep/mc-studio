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
  System.out.println("GODONE_LIFE_SQUAD "+n+" assertions passed");
 }
}
