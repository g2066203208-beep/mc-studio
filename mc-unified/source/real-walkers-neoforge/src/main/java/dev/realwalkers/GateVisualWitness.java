package dev.realwalkers;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

final class GateVisualWitness {
    private GateVisualWitness(){}
    static boolean seesChangedAssociation(ServerLevel l,Walker entrant,List<Entity> before,List<Entity> now,List<Walker> guards){
        var changed=new HashSet<>(before);
        for(var e:now)if(!changed.add(e))changed.remove(e);
        for(var guard:guards){
            if(guard.level()!=l||!guard.isAlive()||guard.distanceToSqr(entrant)>144||!guard.hasLineOfSight(entrant))continue;
            for(var e:changed)if(e.level()==l&&e.isAlive()&&guard.distanceToSqr(e)<=144&&guard.hasLineOfSight(e)){
                var heading=guard.getLookAngle();var aim=e.getEyePosition().subtract(guard.getEyePosition()).normalize();
                if(heading.dot(aim)>=.15)return true;
            }
        }
        return false;
    }
}
