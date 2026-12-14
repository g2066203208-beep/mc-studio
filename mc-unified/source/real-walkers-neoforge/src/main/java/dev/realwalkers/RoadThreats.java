package dev.realwalkers;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

/** Lightweight visible nearby hostile reactions. No traveler discovers targets through walls. */
final class RoadThreats {
    static final String ESCORT="GodoneRoadEscort";
    private static final boolean ON=Boolean.getBoolean("godone.roadThreats");
    private static final Map<Walker,State> ACTIVE=new WeakHashMap<>();
    private static final class State {long scanAt,retryAt,nextSwing;Mob hostile;boolean defending;}
    private RoadThreats(){}
    static boolean enabled(){return ON||CityGateGuards.active();}
    static boolean isEscort(Walker w){return enabled()&&w.getPersistentData().getBoolean(ESCORT);}
    static void forget(Walker w){ACTIVE.remove(w);}
    static Mob nearby(ServerLevel level,Walker w,long tick){
        if(!enabled()||w.isPassenger())return null;
        var st=ACTIVE.computeIfAbsent(w,key->new State());
        if(tick>=st.scanAt){
            st.scanAt=tick+18+Math.floorMod(w.getUUID().hashCode(),12);
            st.hostile=null;
            double limit=8.5*8.5;int checked=0;
            for(var m:level.getEntitiesOfClass(Mob.class,w.getBoundingBox().inflate(8.5,3,8.5),e->e instanceof Enemy&&e.isAlive()&&!w.isAlliedTo(e))){
                double d=w.distanceToSqr(m);
                if(d>=limit||(d>25&&m.getTarget()!=w))continue;
                if(++checked>4)break;
                if(w.hasLineOfSight(m)){st.hostile=m;limit=d;}
            }
        }
        var target=st.hostile;
        if(target==null||!target.isAlive()||target.level()!=level||target.distanceToSqr(w)>9*9){
            if(st.defending){st.defending=false;w.journeyCombatVisual(false);w.setTarget(null);}
            return null;
        }
        return target;
    }
    static boolean holdOff(Walker w,Mob hostile,long now){
        var st=ACTIVE.get(w);
        if(st==null||!isEscort(w)||!w.onGround())return false;
        if(!Duel.weaponEligible(w)||!Duel.inRange(w,hostile)||!Duel.canContact(w,hostile))return false;
        w.getNavigation().stop();w.setTarget(hostile);w.lookAt(hostile,35,30);w.journeyCombatVisual(true);st.defending=true;
        if(now>=st.nextSwing&&Duel.battlePending(w)==null){st.nextSwing=now+12;Duel.requestAttack(w,hostile);}
        return true;
    }
    static boolean beginRetreat(Walker w,long now){
        var s=ACTIVE.get(w);
        if(s==null||now<s.retryAt)return false;
        s.retryAt=now+32;return true;
    }
    static boolean safer(Vec3 actor,Vec3 hostile,Vec3 dest){
        return dest.distanceToSqr(hostile)>=actor.distanceToSqr(hostile)+9;
    }
}
