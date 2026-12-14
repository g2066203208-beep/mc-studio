package dev.realwalkers.encounter;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Opt-in fictional escort formations. No ambient spawn, player restraint or save mutation. */
@EventBusSubscriber(modid="realwalkers")
public final class PrisonerEscort {
    private static final int MAX_CAPTIVES=3, MAX_GROUPS=2, MAX_TRAIL=32;
    private static final double SPACING=2.3, JOIN_DISTANCE_SQ=10*10;
    private static final Map<ServerLevel, Map<UUID, Group>> GROUPS=new WeakHashMap<>();
    private PrisonerEscort() {}

    private static final class Group {
        final List<UUID> captives;
        final ArrayDeque<Vec3> trail=new ArrayDeque<>();
        long freezeUntil;
        Group(List<UUID> captives){this.captives=new ArrayList<>(captives);}
    }

    /** Call on the server thread with explicitly selected nearby idle encounter NPCs only. */
    public static boolean start(ServerLevel level, PathfinderMob guard, List<PathfinderMob> captives) {
        if (!Boolean.getBoolean("godone.prisonerEscort") || guard==null || captives==null
            || captives.isEmpty() || captives.size()>MAX_CAPTIVES || !eligible(level,guard)) return false;
        Map<UUID, Group> groups=GROUPS.computeIfAbsent(level, key->new HashMap<>());
        if(groups.size()>=MAX_GROUPS || owns(level,guard.getUUID())) return false;
        var ids=new ArrayList<UUID>(captives.size());
        for(PathfinderMob captive:captives){
            if(!eligible(level,captive)||captive==guard||ids.contains(captive.getUUID())
                ||captive.distanceToSqr(guard)>JOIN_DISTANCE_SQ||owns(level,captive.getUUID()))return false;
            ids.add(captive.getUUID());
        }
        var group=new Group(ids);
        group.trail.add(guard.position());
        groups.put(guard.getUUID(),group);
        return true;
    }

    /** True only for active encounter captives; use to suppress competing ambient navigation
     *  or to attach a cosmetic renderer marker. This does not itself provide a client visual. */
    public static boolean isCaptive(ServerLevel level, UUID actor){
        var groups=GROUPS.get(level);
        return groups!=null&&groups.values().stream().anyMatch(g->g.captives.contains(actor));
    }

    /** Release the group through the owning encounter's in-game rescue logic. */
    public static boolean release(ServerLevel level, UUID guard){
        var groups=GROUPS.get(level);
        if(groups==null)return false;
        var g=groups.remove(guard);
        if(g==null)return false;
        stopFollowers(level,g);
        if(groups.isEmpty())GROUPS.remove(level);
        return true;
    }

    /** Scoped rescue of exactly the selected captive, leaving other links intact. */
    static boolean rescue(ServerLevel level, UUID captive) {
        var groups=GROUPS.get(level);
        if(groups==null)return false;
        var follower=walker(level,captive);
        if(follower==null)return false;
        var it=groups.values().iterator();
        while(it.hasNext()){
            var group=it.next();
            if(!PrisonerRescuePolicy.removeOne(group.captives,captive))continue;
            follower.getNavigation().stop();
            if(group.captives.isEmpty())it.remove();
            if(groups.isEmpty())GROUPS.remove(level);
            return true;
        }
        return false;
    }

    static void drawActive(ServerLevel level){
        var groups=GROUPS.get(level);
        if(groups==null)return;
        for(var entry:groups.entrySet()){
            var guard=walker(level,entry.getKey());
            if(guard==null)continue;
            PathfinderMob prev=guard;
            for(UUID id:entry.getValue().captives){
                var captive=walker(level,id);
                if(captive==null){prev=null;continue;}
                PrisonerEscortInteraction.draw(level,prev,captive,prev==guard);
                prev=captive;
            }
        }
    }

    private static boolean owns(ServerLevel level, UUID actor){
        var groups=GROUPS.get(level);
        return groups!=null&&(groups.containsKey(actor)||isCaptive(level,actor));
    }

    private static boolean eligible(ServerLevel level, PathfinderMob actor){
        return actor!=null&&actor.level()==level&&BuiltInRegistries.ENTITY_TYPE.getKey(actor.getType()).toString().equals("realwalkers:walker")&&actor.isAlive()&&!actor.isPassenger()&&!actor.isVehicle();
    }

    private static PathfinderMob walker(ServerLevel level, UUID actor){
        Entity e=level.getEntity(actor);
        return e instanceof PathfinderMob w&&eligible(level,w)?w:null;
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post ev){
        if(GROUPS.isEmpty()||ev.getServer().getTickCount()%8!=0)return;
        for(ServerLevel level:ev.getServer().getAllLevels()){
            var groups=GROUPS.get(level);
            if(groups==null)continue;
            var ending=new ArrayList<UUID>();
            for(var entry:groups.entrySet()){
                var guard=walker(level,entry.getKey());
                var group=entry.getValue();
                if(guard==null){ending.add(entry.getKey());continue;}
                var followers=new ArrayList<PathfinderMob>(group.captives.size());
                boolean whole=true;
                for(UUID id:group.captives){
                    var w=walker(level,id);
                    if(w==null||w.distanceToSqr(guard)>32*32){whole=false;break;}
                    followers.add(w);
                }
                if(!whole){
                    stopFollowers(level,group);
                    if(group.freezeUntil==0)group.freezeUntil=level.getGameTime()+120;
                    if(level.getGameTime()>=group.freezeUntil)ending.add(entry.getKey());
                    continue; // Never bridge missing actors by teleports or replacements.
                }
                group.freezeUntil=0;
                Vec3 now=guard.position(), last=group.trail.peekFirst();
                if(now.distanceToSqr(last)>8*8){ending.add(entry.getKey());continue;}
                if(now.distanceToSqr(last)>.55*.55){
                    group.trail.addFirst(now);
                    if(group.trail.size()>MAX_TRAIL)group.trail.removeLast();
                }
                PathfinderMob predecessor=guard;
                for(int i=0;i<followers.size();i++){
                    var w=followers.get(i);
                    Vec3 next=behind(now,group.trail,(i+1)*SPACING);
                    if(next==null || predecessor.distanceToSqr(w)<1.5*1.5 || w.position().distanceToSqr(next)<.85*.85){
                        w.getNavigation().stop();
                    } else {
                        w.getNavigation().moveTo(next.x,next.y,next.z,0.85);
                    }
                    predecessor=w;
                }
            }
            for(UUID guard:ending)release(level,guard);
        }
    }

    private static void stopFollowers(ServerLevel level,Group g){
        for(UUID id:g.captives){
            var w=walker(level,id);
            if(w!=null)w.getNavigation().stop();
        }
    }

    /** Interpolated points along the actual guard footsteps, including around bends. */
    private static Vec3 behind(Vec3 start,ArrayDeque<Vec3> trail,double distance){
        Vec3 a=start;
        for(var b:trail){
            double length=a.distanceTo(b);
            if(length>1e-6){
                if(length>=distance)return a.lerp(b,distance/length);
                distance-=length;
                a=b;
            }
        }
        return null;
    }
}
