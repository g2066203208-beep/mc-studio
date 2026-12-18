package dev.realwalkers;

import java.util.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import dev.realwalkers.encounter.GodoneRestraints;

/** Recognition is local to the posting territory and needs repeated direct sight. */
@EventBusSubscriber(modid="realwalkers")
public final class WantedSightWatch{
 private static final String ROLE="GodoneWantedRole";
 private static final Map<Key,Seen> passes=new HashMap<>();
 private static final Map<UUID,Long> detainCooldown=new HashMap<>();
 private enum Role { CIVILIAN, RIGHTEOUS, REWARD_SEEKER, BOUNTY_HUNTER, POLICE }
 private record Key(UUID observer,UUID target,String district){}
 private record Seen(int score,long first,long last,boolean reacted){}
 static int recognition(int previous,boolean visible){return Math.clamp(previous+(visible?20:-25),0,100);}
 @SubscribeEvent public static void stop(ServerStoppedEvent e){passes.clear();detainCooldown.clear();}
 @SubscribeEvent(priority=EventPriority.LOWEST) public static void tick(ServerTickEvent.Post e){
  if(e.getServer().getTickCount()%10!=0)return;
  var l=e.getServer().overworld();long now=l.getGameTime();
  passes.entrySet().removeIf(x->now-x.getValue().last()>120);
  detainCooldown.values().removeIf(t->now>t+600);
  var db=WantedWarrants.get(l);if(db.posted.isEmpty())return;
  var seenCases=new HashSet<String>();
  for(var record:db.posted.values()){
   var w=db.seals.get(record.caseId());if(w==null)continue;
   var area=record.territory();
   if(!(l.getEntity(w.target()) instanceof LivingEntity target)||!target.isAlive()||target.isSpectator()||
       target instanceof ServerPlayer p&&p.isCreative()||!area.equals(WantedWarrants.location(l,target.blockPosition()))||
       !area.equals(WantedWarrants.location(l,record.position()))||
       WantedWarrants.verify(l,record.caseId(),w.target(),w.issuer())==null||
       !seenCases.add(area+"/"+w.target()))continue;
   for(var observer:l.getEntitiesOfClass(Walker.class,new AABB(target.blockPosition()).inflate(15,5,15),
       a->a.isAlive()&&a!=target&&!a.isSleeping()&&!a.isPassenger()&&!a.isLawfullyRestrained())){
    if(!area.equals(WantedWarrants.location(l,observer.blockPosition())))continue;
    var k=new Key(observer.getUUID(),target.getUUID(),area);var old=passes.get(k);
    var eye=target.getEyePosition().subtract(observer.getEyePosition());
    boolean visible=eye.lengthSqr()<12*12&&observer.getViewVector(1).dot(eye.normalize())>.59&&observer.hasLineOfSight(target);
    if(!visible){if(old!=null)passes.put(k,new Seen(recognition(old.score(),false),old.first(),old.last(),false));continue;}
    if(old==null&&passes.size()>=2048)continue;
    int score=recognition(old==null?0:old.score(),true);boolean already=old!=null&&old.reacted();
    passes.put(k,new Seen(score,old==null?now:old.first(),now,already||score==100));
    observer.getLookControl().setLookAt(target,30,25);
    if(score<100)continue;
    var role=role(observer);
    switch(role){
     case CIVILIAN->{
      if(!already){
       com.mojang.logging.LogUtils.getLogger().info("GODONE_WARRANT_REPORT area={} witness={} target={}",area,observer.getUUID(),target.getUUID());
       CityPatrols.request(l,area,target,target.blockPosition());
       for(var guard:l.getEntitiesOfClass(Walker.class,observer.getBoundingBox().inflate(18,4,18),g->role(g)==Role.POLICE&&g.isAlive()&&area.equals(WantedWarrants.location(l,g.blockPosition()))))
        guard.getLookControl().setLookAt(target,45,35);
       for(var p:l.players())if(p.distanceToSqr(observer)<14*14)p.displayClientMessage(Component.literal("附近居民向卫兵报告了可疑人员。"),true);
      }
     }
     case RIGHTEOUS, BOUNTY_HUNTER, REWARD_SEEKER->{
      if(role!=Role.RIGHTEOUS&&w.reward()<=0)continue;
      if(observer.getTarget()!=null&&observer.getTarget()!=target)continue;
      if(observer.distanceToSqr(target)>4){if(observer.getNavigation().isDone())observer.getNavigation().moveTo(target,.92);}
      else if(now%20==0){observer.swing(net.minecraft.world.InteractionHand.MAIN_HAND);observer.doHurtTarget(target);}
     }
     case POLICE->{
      if(observer.distanceToSqr(target)>4){if(observer.getNavigation().isDone())observer.getNavigation().moveTo(target,1.0);continue;}
      if(!observer.getMainHandItem().is(GodoneRestraints.ITEM.get()))continue;
      if(target instanceof Walker suspect&&GodoneRestraints.authorize(observer,suspect,40)&&GodoneRestraints.arrest(observer,suspect)){
       com.mojang.logging.LogUtils.getLogger().info("GODONE_WARRANT_NPC_ARREST issuer={} posting={} suspect={}",w.issuer(),area,suspect.getUUID());
      }else if(target instanceof ServerPlayer p&&now>=detainCooldown.getOrDefault(p.getUUID(),0L)){
       detainCooldown.put(p.getUUID(),now+240);
       p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,70,4,false,false,true));
       p.displayClientMessage(Component.literal("卫兵已拦住你；签发地："+w.issuer()),true);
      }
     }
    }
   }
  }
 }
 public static boolean isPolice(Walker w){return role(w)==Role.POLICE;}
 static Role role(Walker w){
  if(CityGateGuards.ownsMotion(w)||JusticePrecinct.owns(w))return Role.POLICE;
  try{return Role.valueOf(w.getPersistentData().getString(ROLE));}catch(IllegalArgumentException e){return Role.CIVILIAN;}
 }
 @SubscribeEvent public static void commands(RegisterCommandsEvent e){
  var root=Commands.literal("godone_wanted_role").requires(c->c.hasPermission(2));
  var target=Commands.argument("target",EntityArgument.entity());
  for(var role:Role.values())target.then(Commands.literal(role.name().toLowerCase(Locale.ROOT)).executes(c->{
   if(!(EntityArgument.getEntity(c,"target") instanceof Walker w))return 0;
   w.getPersistentData().putString(ROLE,role.name());return 1;
  }));
  e.getDispatcher().register(root.then(target));
 }
}
