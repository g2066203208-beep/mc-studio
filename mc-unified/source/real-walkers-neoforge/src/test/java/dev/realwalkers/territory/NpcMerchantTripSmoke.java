package dev.realwalkers.territory;
import java.util.*;
import static dev.realwalkers.territory.NpcMerchantTrip.*;
public final class NpcMerchantTripSmoke{
 private static final UUID id=UUID.randomUUID(),wagon=UUID.randomUUID(),rider=UUID.randomUUID();
 private static final Hub village=new Hub("village","src-bin","src-bay","src-yard","src-exit"),
      factory=new Hub("mechanical","dst-bin","dst-bay","dst-yard","dst-exit");
 private static final Consignment grain=new Consignment("minecraft:wheat",16),flour=new Consignment("create:wheat_flour",12);
 private static final Route world=new Route(id,wagon,rider,village,factory,grain,flour);
 private static State apply(State s,String place,boolean dock,boolean permission,boolean off,boolean stationary,Receipt r,boolean noStock){
     return next(world,s,new Testimony(id,wagon,rider,s.revision(),place,stationary,off,true,permission,dock,noStock,r)).state();
 }
 private static Receipt actual(State s,String warehouse,Action a,Consignment goods){return new Receipt(id,s.revision(),warehouse,a,goods);}
 private static void eq(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
 private static void scenario(boolean loaded){
  var s=State.start();
  s=apply(s,"src-bay",true,true,true,true,null,false);eq(s.phase(),Phase.LOAD_OUTBOUND);
  var load=actual(s,"src-bin",Action.LOAD,grain);
  eq(apply(s,"src-bay",true,true,false,true,load,false),s);
  s=apply(s,"src-bay",true,true,true,true,load,false);eq(s.phase(),Phase.LEAVE_SOURCE_DOCK);
  s=apply(s,"src-exit",true,true,false,false,null,false);
  s=apply(s,"dst-yard",false,false,true,true,null,false);eq(s.phase(),Phase.RESERVE_RECEIVER);
  eq(apply(s,"dst-gate",true,true,false,true,null,false),s);
  eq(apply(s,"dst-yard",true,false,true,true,null,false),s);
  s=apply(s,"dst-yard",true,true,true,true,null,false);
  s=apply(s,"dst-bay",true,true,true,true,null,false);
  eq(apply(s,"dst-bay",true,true,true,true,load,false),s);
  s=apply(s,"dst-bay",true,true,true,true,actual(s,"dst-bin",Action.UNLOAD,grain),false);
  s=apply(s,"dst-bay",true,true,true,true,loaded?actual(s,"dst-bin",Action.LOAD,flour):null,!loaded);
  eq(s.phase(),Phase.LEAVE_RECEIVER_DOCK);eq(s.backhaulLoaded(),loaded);
  s=apply(s,"dst-exit",true,true,false,false,null,false);
  s=apply(s,"src-yard",false,false,true,true,null,false);
  s=apply(s,"src-yard",true,true,true,true,null,false);
  s=apply(s,"src-bay",true,true,true,true,null,false);
  if(loaded){eq(s.phase(),Phase.UNLOAD_BACKHAUL);s=apply(s,"src-bay",true,true,true,true,actual(s,"src-bin",Action.UNLOAD,flour),false);}
  eq(s.phase(),Phase.PARK_HOME);
  eq(apply(s,"src-bay",true,true,true,true,null,false),s);
  s=apply(s,"src-yard",true,true,true,true,null,false);eq(s.phase(),Phase.DISPATCH_COMPLETE);
 }
 public static void main(String...a){
   scenario(true);scenario(false);
   System.out.println("NPC merchant: load, reserved off-road staging, physical transfers, cargo replay veto, distinct exit, park home PASS");
 }
}
