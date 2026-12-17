package dev.realwalkers;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

/** Physical pathing reaction to a nearby fictional shade; idle worlds pay no creature scan. */
@EventBusSubscriber(modid="realwalkers")
final class AbyssFear {
 private static final String BRAVE="godone_abyss_brave";
 private static final Map<Mob,Panic> PANIC=new WeakHashMap<>();
 private static final class Panic {
  long until,next;UUID threat;Goal goal;boolean engaged;
 }
 static void nearby(ServerLevel l,Entity shade){
  var mobs=l.getEntitiesOfClass(Mob.class,shade.getBoundingBox().inflate(12,5,12),m->m.isAlive()&&!m.isNoAi()
    &&!m.getTags().contains("godone_abyss_shade")&&!m.isPassenger()&&m.distanceToSqr(shade)<=144);
  int budget=24;for(var m:mobs){
   if(budget--<=0)break;
   var r=PANIC.computeIfAbsent(m,k->new Panic());
   r.threat=shade.getUUID();r.until=l.getGameTime()+32;
   if(!(m instanceof Walker)&&r.goal==null){
    r.goal=new Goal(){
     {setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK,Flag.TARGET));}
     @Override public boolean canUse(){return alive(m,r);}
     @Override public boolean canContinueToUse(){return alive(m,r);}
     @Override public void tick(){react(m,r);}
     @Override public boolean requiresUpdateEveryTick(){return true;}
     @Override public void stop(){m.setSprinting(false);m.getNavigation().stop();}
    };
    m.goalSelector.addGoal(0,r.goal);
   }
  }
 }
 private static boolean alive(Mob m,Panic r){
  return m.level() instanceof ServerLevel l&&m.isAlive()&&!m.isPassenger()&&r.until>=l.getGameTime()
     &&l.getEntity(r.threat) instanceof LivingEntity shade&&shade.isAlive()&&!GodoneAbyss.protectedGround(l,m.blockPosition());
 }
 static boolean owns(Walker w){
  var p=PANIC.get(w);if(p==null||!alive(w,p))return false;
  react(w,p);return true;
 }
 @SubscribeEvent static void unload(EntityLeaveLevelEvent e){
  if(e.getLevel().isClientSide||!(e.getEntity() instanceof Mob m))return;
  var r=PANIC.remove(m);if(r!=null&&r.goal!=null)m.goalSelector.removeGoal(r.goal);
 }
 @SubscribeEvent static void clean(EntityTickEvent.Post e){
  if(!(e.getEntity() instanceof Mob m)||m.level().isClientSide||m.tickCount%20!=0)return;
  var r=PANIC.get(m);if(r==null||alive(m,r))return;
  if(r.goal!=null)m.goalSelector.removeGoal(r.goal);
  if(r.engaged){m.setSprinting(false);m.getNavigation().stop();}
  PANIC.remove(m);
 }
 private static void react(Mob m,Panic r){
  var l=(ServerLevel)m.level();var shade=(LivingEntity)l.getEntity(r.threat);
  if(shade==null)return;
  if(m.getTarget()!=null)m.setTarget(null);
  long now=l.getGameTime();if(now<r.next)return;
  r.next=now+10;r.engaged=true;
  boolean brave=m instanceof Walker w&&(m.getTags().contains(BRAVE)||CityGateGuards.ownsMotion(w)||CityPatrols.ownsMotion(w));
  if(brave){
   m.getLookControl().setLookAt(shade,36,28);
   if(m.closerThan(shade,2.35)&&m.hasLineOfSight(shade)){
    m.getNavigation().stop();m.setSprinting(false);m.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    shade.hurt(l.damageSources().mobAttack(m),3.0f);
   }else m.getNavigation().moveTo(shade,1.15);
   return;
  }
  m.setSprinting(true);
  var away=m instanceof PathfinderMob pf?DefaultRandomPos.getPosAway(pf,12,6,shade.position()):null;
  if(away!=null&&away.distanceToSqr(shade.position())>m.distanceToSqr(shade)
      &&m.getNavigation().moveTo(away.x,away.y,away.z,1.45))return;
  var dir=m.position().subtract(shade.position()).multiply(1,0,1).normalize();
  if(dir.lengthSqr()<.1)dir=new Vec3(1,0,0);
  for(int i=0;i<6;i++){
   double angle=(i==0?0:(i%2==0?-1:1)*(.39+(i/2)*.28));
   var v=m.position().add(dir.yRot((float)angle).scale(7+i));
   var desired=BlockPos.containing(v);
   if(!l.hasChunkAt(desired))continue;
   boolean water=m.getNavigation() instanceof WaterBoundPathNavigation;
   var q=water?desired:l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,desired);
   if(water?l.getFluidState(q).isEmpty():Math.abs(q.getY()-m.getY())>4||
       !l.getBlockState(q.below()).isFaceSturdy(l,q.below(),Direction.UP))continue;
   if(q.distToCenterSqr(shade.position())<=m.distanceToSqr(shade))continue;
   if(m.getNavigation().moveTo(q.getX()+.5,q.getY(),q.getZ()+.5,1.45))return;
  }
  // No path: visibly face the threat; never teleport the creature or dig an escape path.
  m.setSprinting(false);m.getNavigation().stop();m.getLookControl().setLookAt(shade,40,38);
 }
}
