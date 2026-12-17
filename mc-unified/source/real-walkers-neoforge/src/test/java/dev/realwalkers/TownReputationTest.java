package dev.realwalkers;
import java.util.*;
import net.minecraft.nbt.CompoundTag;

public final class TownReputationTest {
 static void need(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] argv){
   var db=new TownReputation();UUID person=UUID.randomUUID(),victim=UUID.randomUUID(),witness=UUID.randomUUID();
   var city=new TownReputation.Key("realm_001",null,person);
   var other=new TownReputation.Key("realm_002",null,person);
   var direct=new TownReputation.Key("realm_001",victim,person);
   var aware=new TownReputation.Key("realm_001",witness,person);
   need(db.score(city)==0&&db.score(other)==0);
   need(db.apply(city,TownReputation.Act.TRADE,1)&&!db.apply(city,TownReputation.Act.TRADE,2));
   need(db.score(city)==2&&db.score(other)==0);
   need(db.apply(direct,TownReputation.Act.PRIVATE_ASSAULT,10)&&db.score(direct)==-26&&db.score(aware)==0&&db.score(city)==2);
   need(db.apply(city,TownReputation.Act.ASSAULT,15)&&!db.apply(city,TownReputation.Act.ASSAULT,174));
   need(db.apply(city,TownReputation.Act.ASSAULT,175));
   for(var tick=1;tick<1000;tick++)db.apply(city,TownReputation.Act.THEFT,tick+1000);
   need(db.score(city)==-100&&db.rows.get(city).history.size()==TownReputation.HISTORY);
   for(var day=1;day<500;day++)db.apply(city,TownReputation.Act.TRADE,day*24000L);
   need(db.score(city)==24&&db.score(other)==0);
   need(db.apply(city,TownReputation.Act.BOUNTY,520*24000L)&&db.score(city)==32);
   need(!db.apply(city,TownReputation.Act.TRADE,521*24000L)&&db.score(city)==32);
   need(!db.apply(new TownReputation.Key("",null,person),TownReputation.Act.ASSAULT,100));
   need(!db.apply(new TownReputation.Key("realm_001",person,person),TownReputation.Act.BOUNTY,100));
   var copy=TownReputation.load(db.save(new CompoundTag(),null),null);
   need(copy.score(city)==32&&copy.score(other)==0&&copy.score(direct)==-26&&copy.score(aware)==0);
   need(copy.rows.get(city).history.size()==TownReputation.HISTORY&&copy.rows.get(city).repeats.equals(db.rows.get(city).repeats));
   need(TownReputation.reaction(-26,40).startsWith("你之前伤过我"));
   need(TownReputation.standing(100,100)==100&&TownReputation.standing(-100,-100)==-100);
   System.out.println("PASS town separation, private memory, anti-grind, capped history, timestamps, NBT and reactions");
 }
}
