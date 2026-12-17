package dev.realwalkers;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
/** Bounded interruption for walkers; no task/waypoint mutation, chunk tickets or teleports. */
public final class WallRest {
 private static final Map<Walker,State> STATES=new WeakHashMap<>();
 private static final int DURATION=100;
 private static final class State{Vec3 last;double fatigue;long next,until;BlockPos stand;Direction wall;boolean resting;}
 private WallRest(){}
 public static boolean step(ServerLevel l,Walker n){
   var s=STATES.computeIfAbsent(n,unused->new State());
   var now=l.getGameTime();var here=n.position();
   if(n.isPassenger()||n.isVehicle()||!n.onGround()||n.isInWater()||n.getTarget()!=null||n.isLawfullyRestrained()){
     cancel(n,s,now);s.last=here;return false;
   }
   if(s.stand!=null){
     if(!safe(l,s.stand,s.wall)||now>=s.until||n.greetingGesture()!=SocialGesture.NONE&&n.greetingGesture()!=SocialGesture.WALL_REST){
       cancel(n,s,now);return false;
     }
     if(!s.resting&&Vec3.atBottomCenterOf(s.stand).distanceToSqr(here)<.32){
       n.getNavigation().stop();s.resting=true;s.until=now+DURATION;n.setGesture(now,SocialGesture.WALL_REST);
     }else if(!s.resting&&n.getNavigation().isDone()){cancel(n,s,now);return false;}
     if(s.resting){
       if(Vec3.atBottomCenterOf(s.stand).distanceToSqr(here)>.55){cancel(n,s,now);return false;}
       float yaw=s.wall.getOpposite().toYRot();n.setYRot(yaw);n.setYBodyRot(yaw);n.setYHeadRot(yaw);
     }
     s.last=here;return true;
   }
   if(s.last!=null&&!n.getNavigation().isDone()){
     double d=s.last.subtract(here).horizontalDistance();if(d<1)s.fatigue=Math.min(48,s.fatigue+d);
   }
   s.last=here;
   if(s.fatigue<36||now<s.next||activeGesture(n,now)||n.isUsingItem())return false;
   s.next=now+60;
   var base=n.blockPosition();
   for(int[] a:new int[][]{{-2,0},{0,-2},{2,0},{0,2},{-2,-1},{-1,-2},{2,1},{1,2},{-1,0},{1,0},{0,-1},{0,1}}){
     var p=base.offset(a[0],0,a[1]);
     for(var dir:Direction.Plane.HORIZONTAL){
       if(!safe(l,p,dir)||!l.noCollision(n,n.getBoundingBox().move(Vec3.atBottomCenterOf(p).subtract(here)))
          ||!l.getEntities((net.minecraft.world.entity.Entity)n,new net.minecraft.world.phys.AABB(p).inflate(.2,1,.2),e->e.isAlive()&&e.isPickable()).isEmpty())continue;
       var path=n.getNavigation().createPath(p,0);
       if(path!=null&&path.canReach()&&path.getNodeCount()<=9&&n.getNavigation().moveTo(path,.82)){
         s.stand=p;s.wall=dir;s.until=now+70;return true;
       }
     }
   }
   return false;
 }
 private static boolean activeGesture(Walker n,long now){return n.greetingGesture()!=SocialGesture.NONE && now-n.greetingWaveAt()<n.greetingGesture().ticks;}
 private static boolean safe(ServerLevel l,BlockPos p,Direction wall){
   var b=p.relative(wall);
   if(l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)==null||l.getChunkSource().getChunkNow(b.getX()>>4,b.getZ()>>4)==null)return false;
   return l.getBlockState(p.below()).isFaceSturdy(l,p.below(),Direction.UP)
       &&l.isEmptyBlock(p)&&l.isEmptyBlock(p.above())
       &&l.getBlockState(b).isFaceSturdy(l,b,wall.getOpposite())
       &&l.getBlockState(b.above()).isFaceSturdy(l,b.above(),wall.getOpposite());
 }
 public static void interrupt(Walker n){var s=STATES.get(n);if(s!=null&&s.stand!=null)cancel(n,s,n.level().getGameTime());}
 private static void cancel(Walker n,State s,long now){
   if(s.stand!=null){n.getNavigation().stop();s.next=now+160;if(s.resting)s.fatigue=0;s.stand=null;s.resting=false;}
   if(n.greetingGesture()==SocialGesture.WALL_REST)n.clearGesture();
 }
}
