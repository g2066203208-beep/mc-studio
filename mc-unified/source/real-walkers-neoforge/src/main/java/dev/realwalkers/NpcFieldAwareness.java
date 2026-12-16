package dev.realwalkers;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

import static java.lang.Math.*;

/** A bounded, server-local perception and movement layer. It never calls a model or loads chunks. */
public final class NpcFieldAwareness {
    private static final String MEMORY="GodoneLocalFieldMemory", SQUAD="GodoneRoadSquad";
    private record Lane(double ahead,double across) {}
    public record Context(String faction,String squad,String lastEvent,BlockPos lastSeenAt,long observedAt) {}
    private static final class State {
        long senseAt,retryAt,movingUntil,attackAt;
        BlockPos bypass;
        Mob threat;
        Entity obstruction;
        boolean defending;
    }
    private static final Map<Walker,State> states=new WeakHashMap<>();
    private NpcFieldAwareness(){}
    public static Context context(Walker npc){
        var n=npc.getPersistentData();
        var memory=n.getCompound(MEMORY);
        return new Context(npc.social.faction,n.getString(SQUAD),memory.getString("Event"),
            BlockPos.of(memory.getLong("Where")),memory.getLong("When"));
    }
    private static void remember(Walker npc,String kind,BlockPos at,long now){
        var n=new CompoundTag();n.putString("Event",kind);n.putLong("Where",at.asLong());n.putLong("When",now);
        npc.getPersistentData().put(MEMORY,n); // one recent actionable event per NPC, bounded in world NBT
    }
    static boolean inLane(double dx,double dz,double fx,double fz,double halfWidth,double lookAhead){
        var lane=new Lane(dx*fx+dz*fz,dx*(-fz)+dz*fx);
        return lane.ahead()>.12&&lane.ahead()<lookAhead&&abs(lane.across())<halfWidth;
    }
    static boolean sameSquad(String a,String b){return !a.isBlank()&&a.equals(b);}
    static boolean retreatPoint(Vec3 current,Vec3 target,Vec3 danger){
        return target.subtract(danger).horizontalDistanceSqr()>current.subtract(danger).horizontalDistanceSqr()+1.25;
    }
    private static boolean visibleThreat(Walker w,Mob mob){
        if(!(mob instanceof Enemy)||!mob.isAlive()||w.isAlliedTo(mob)||!w.hasLineOfSight(mob))return false;
        var victim=mob.getTarget();
        if(victim==w)return true;
        if(victim instanceof Walker other)
            return sameSquad(w.getPersistentData().getString(SQUAD),other.getPersistentData().getString(SQUAD));
        // A nearby invader in melee range is a threat; do not chase distant neutral-by-behavior mobs.
        return w.distanceToSqr(mob)<9 && !(mob instanceof net.minecraft.world.entity.monster.EnderMan);
    }
    /** Returns true while a local action owns movement. The caller retains the scheduled road destination. */
    public static boolean step(ServerLevel level,Walker w,BlockPos goal,Predicate<BlockPos> safe,
                               boolean allowDefend){
        if(w.isPassenger()||w.isSleeping()||!w.isAlive()||!w.onGround())return false;
        var st=states.computeIfAbsent(w,key->new State());
        long now=level.getGameTime();
        Vec3 here=w.position(),route=Vec3.atBottomCenterOf(goal).subtract(here);
        double norm=route.horizontalDistance();if(norm<.20)return false;
        double fx=route.x/norm,fz=route.z/norm;
        if(now>=st.senseAt){
            st.senseAt=now+8+floorMod(w.getUUID().hashCode(),5);
            st.threat=null;st.obstruction=null;double nearest=Double.POSITIVE_INFINITY,blocker=Double.POSITIVE_INFINITY;
            for(var e:level.getEntities(w,w.getBoundingBox().inflate(7.0,2,7.0),a->a.isAlive()&&!a.isSpectator()
                      &&(a instanceof LivingEntity||a.isVehicle()))){
                if(w.isPassengerOfSameVehicle(e)||e.getVehicle()!=null)continue;
                double dx=e.getX()-here.x,dz=e.getZ()-here.z,d=w.distanceToSqr(e);
                if(e instanceof Mob m&&d<nearest&&visibleThreat(w,m)){nearest=d;st.threat=m;}
                if(d<blocker&&inLane(dx,dz,fx,fz,max(.92,e.getBbWidth()*.70+.45),e.isVehicle()?6.0:4.2)){
                    blocker=d;st.obstruction=e;
                }
            }
        }
        var enemy=st.threat;
        if(enemy!=null&&enemy.isAlive()&&enemy.level()==level&&w.distanceToSqr(enemy)<44){
            if(now>=st.retryAt)remember(w,"hostile_nearby",enemy.blockPosition(),now);
            if(allowDefend&&w.getHealth()>w.getMaxHealth()*.40f&&w.hasLineOfSight(enemy)&&w.distanceToSqr(enemy)<=5.8){
                w.getNavigation().stop();st.bypass=null;st.defending=true;
                w.lookAt(enemy,35,30);w.journeyCombatVisual(true);w.setTarget(enemy);
                if(now>=st.attackAt){
                    st.attackAt=now+23;
                    if(Duel.weaponEligible(w)&&Duel.inRange(w,enemy)&&Duel.canContact(w,enemy)){
                        if(Duel.battlePending(w)==null)Duel.requestAttack(w,enemy);
                    }else{w.swing(InteractionHand.MAIN_HAND,true);w.doHurtTarget(enemy);}
                }
                st.retryAt=now+12;return true;
            }
        }else enemy=null;
        if(st.defending){st.defending=false;w.setTarget(null);w.journeyCombatVisual(false);}
        if(st.bypass!=null){
            if(here.subtract(Vec3.atBottomCenterOf(st.bypass)).horizontalDistance()<1||now>=st.movingUntil||w.getNavigation().isDone())st.bypass=null;
            else return true;
        }
        var obstacle=st.obstruction;
        if(enemy==null&&(obstacle==null||!obstacle.isAlive()||obstacle.level()!=level||w.distanceToSqr(obstacle)>38))return false;
        if(now<st.retryAt)return enemy!=null||obstacle!=null;
        st.retryAt=now+14;
        var danger=enemy==null?null:enemy.position();
        if(danger!=null)remember(w,"retreat",enemy.blockPosition(),now);
        int pathChecks=0;
        // Preferred road side is relative to the walking direction. Opposing walkers pick opposite sides.
        for(int side:new int[]{1,-1})for(double lateral:new double[]{2.6,3.8,5.0}){
            double ahead=danger==null?3.0:-2.25;
            var dest=BlockPos.containing(here.x+fx*ahead-fz*side*lateral,here.y,here.z+fz*ahead+fx*side*lateral);
            var at=Vec3.atBottomCenterOf(dest);
            if(!safe.test(dest)||(danger!=null&&!retreatPoint(here,at,danger)))continue;
            var body=w.getBoundingBox().move(at.subtract(here)).inflate(.28,0,.28);
            if(!level.noCollision(w,body)||!level.getEntities(w,body,e->e.isAlive()&&!e.isSpectator()).isEmpty())continue;
            if(++pathChecks>4)break;
            var path=w.getNavigation().createPath(dest,0);
            if(path==null||!path.canReach())continue;
            boolean clear=true;
            for(int i=1;i<path.getNodeCount();i++){
                var p=path.getNodePos(i);
                if(!safe.test(p)){clear=false;break;}
                var sample=w.getBoundingBox().move(Vec3.atBottomCenterOf(p).subtract(here)).inflate(.13,0,.13);
                if(!level.getEntities(w,sample,e->e==obstacle||e instanceof Player&&!e.isSpectator()).isEmpty()){clear=false;break;}
            }
            if(clear&&w.getNavigation().moveTo(path,danger==null?.94:1.10)){
                st.bypass=dest;st.movingUntil=now+78;
                if(danger==null)remember(w,"yielded",obstacle.blockPosition(),now);
                return true;
            }
        }
        w.getNavigation().stop(); // closed passage: never push people, ghost through, or spam repaths
        return true;
    }
}
