package dev.realwalkers.city;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Shared formation state. No forced chunks, actor spawning, camera or recording controls. */
@EventBusSubscriber(modid="aeroprobe")
public final class RoadPatrol {
    public record Gate(int x,int feet,int z){}
    public interface Centerline {
        int xAt(int z);
        default boolean narrowAt(int z){return false;}
    }
    private static final Map<UUID,Squad> OWNERS=new HashMap<>();
    private static final List<Squad> SQUADS=new ArrayList<>();
    private RoadPatrol(){}
    public static boolean drives(FlatRoadPedestrian p){return OWNERS.containsKey(p.getUUID());}
    /** References three existing identities near the start. Does not add or replace an NPC. */
    public static boolean assign(ServerLevel level,Gate from,Gate to,List<FlatRoadPedestrian> actors,Centerline route){
        Objects.requireNonNull(route);
        if(from.equals(to)||actors.size()!=3||from.feet!=to.feet||from.z==to.z||
            actors.stream().anyMatch(n->n.level()!=level||!n.isAlive()||drives(n)||n.distanceToSqr(from.x+.5,from.feet,from.z+.5)>16*16)||
            actors.stream().map(FlatRoadPedestrian::getUUID).distinct().count()!=3||SQUADS.size()>=4)return false;
        var s=new Squad(level,from,to,List.copyOf(actors),route);
        SQUADS.add(s);
        for(var n:actors)OWNERS.put(n.getUUID(),s);
        return true;
    }
    /** Explicit hold/release for an active squad, not a new movement or teleport. */
    public static boolean pause(UUID member,boolean value){
        var s=OWNERS.get(member);
        if(s==null)return false;
        s.manualPause=value;return true;
    }
    @SubscribeEvent public static void onTick(ServerTickEvent.Post event){
        for(var it=SQUADS.iterator();it.hasNext();){
            var squad=it.next();squad.tick();
            if(squad.arrived||squad.failed){
                for(var n:squad.actors)OWNERS.remove(n.getUUID());
                it.remove();
            }
        }
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event){
        for(var squad:SQUADS)squad.halt();
        SQUADS.clear();OWNERS.clear();
    }
    static boolean loadedSurface(ServerLevel level,int x,int feet,int z,Gate a,Gate b,Centerline centerline){
        if(Math.abs(x-centerline.xAt(z))>4||
            z<Math.min(a.z,b.z)-8||z>Math.max(a.z,b.z)+8)return false;
        var chunk=level.getChunkSource().getChunkNow(x>>4,z>>4);if(chunk==null)return false;
        var pos=new BlockPos(x,feet-1,z);var state=chunk.getBlockState(pos);
        boolean nearGate=Math.min(Math.abs(z-a.z),Math.abs(z-b.z))<=7;
        if(!(state.is(Blocks.COARSE_DIRT)||state.is(Blocks.DIRT_PATH)||state.is(Blocks.STONE_BRICKS)||
            (nearGate&&(state.is(Blocks.GRASS_BLOCK)||state.is(Blocks.DIRT)))))return false;
        return chunk.getBlockState(pos.above()).getCollisionShape(level,pos.above()).isEmpty()
            &&chunk.getBlockState(pos.above(2)).getCollisionShape(level,pos.above(2)).isEmpty();
    }
    private static final class Squad{
        final ServerLevel level;final Gate from,to;final List<FlatRoadPedestrian> actors;
        final Centerline centerline;
        double worstLag,logged,lastAdvance=Double.NaN;
        int age,stall; boolean arrived,failed,manualPause;
        Squad(ServerLevel level,Gate from,Gate to,List<FlatRoadPedestrian> actors,Centerline centerline){this.centerline=centerline;this.level=level;this.from=from;this.to=to;this.actors=new ArrayList<>(actors);}
        void halt(){for(var m:actors)m.getNavigation().stop();}
        void tick(){
            if(arrived||failed)return;
            var lead=actors.getFirst();
            for(int slot=0;slot<actors.size();slot++){
                var member=actors.get(slot);
                if(!member.isRemoved()&&member.isAlive())continue;
                if(member.getRemovalReason()==net.minecraft.world.entity.Entity.RemovalReason.KILLED||
                    member.getRemovalReason()==net.minecraft.world.entity.Entity.RemovalReason.DISCARDED){
                    failed=true;halt();System.err.println("GODONE_PATROL_FAIL a member died or was removed");return;
                }
                if(!(level.getEntity(member.getUUID()) instanceof FlatRoadPedestrian replacement)){halt();return;}
                actors.set(slot,replacement);
            }
            lead=actors.getFirst();
            final var activeLead=lead;
            boolean observer=level.players().stream().anyMatch(p->p.isAlive()&&p.distanceToSqr(activeLead)<64*64);
            if(!observer||manualPause){if(age++%8==0)halt();return;}
            if(++age%8!=0)return;
            var u=actors.get(1);var v=actors.get(2);
            var plan=RoadPatrolFormation.plan(lead.getZ(),from.z+.5,to.z+.5,centerline.narrowAt(lead.getBlockZ()),u.getZ(),v.getZ());
            int d=plan.direction();
            double lag=Math.max(Math.abs(lead.getZ()-u.getZ()),Math.abs(lead.getZ()-v.getZ()));
            worstLag=Math.max(worstLag,lag);
            double finish=to.z+.5;
            if(actors.stream().allMatch(n->(finish-n.getZ())*d<=.85)){
                arrived=true;halt();System.out.printf(java.util.Locale.ROOT,"GODONE_PATROL_ARRIVED members=3 leader_z=%.2f follower1_z=%.2f follower2_z=%.2f worst_lag=%.2f%n",lead.getZ(),u.getZ(),v.getZ(),worstLag);return;
            }
            if(!plan.holdLeader()&&(finish-lead.getZ())*d>-4.8)
                steer(lead, lead.getZ()+d*6, 0.0, 1.05, true);
            else lead.getNavigation().stop();
            for(int i=0;i<2;i++){
                var member=actors.get(i+1);var slot=RoadPatrolFormation.slot(plan,i,member.getZ());
                if(slot.speed()==0)member.getNavigation().stop();
                else steer(member,slot.z(),slot.xOffset(),slot.speed(),false);
            }
            double progress=Math.abs(lead.getZ()-from.z-.5);
            if(Double.isNaN(lastAdvance)||progress-lastAdvance>.35){lastAdvance=progress;stall=0;}
            else if(++stall>125){
                failed=true;halt();System.err.printf(java.util.Locale.ROOT,"GODONE_PATROL_FAIL stalled z=%.2f lag=%.2f held=%b%n",lead.getZ(),lag,plan.holdLeader());
            }
            if(progress-logged>=100){logged=progress;System.out.printf(java.util.Locale.ROOT,"GODONE_PATROL_PROGRESS distance=%.1f lag=%.2f grouped=true%n",progress,lag);}
        }
        void steer(FlatRoadPedestrian n,double z,double offset,double speed,boolean leader){
            int dir=to.z<from.z?-1:1;
            // The leader enters B far enough to leave space for both rear positions.
            double end=to.z+.5+dir*5.25;
            if((z-end)*dir>0)z=end;
            int target=(int)Math.floor(z);
            int middle=centerline.xAt(target);
            // Keep the continuous offset on the open road. Vanilla AI chooses its local nodes.
            double x=middle+.5+offset;
            if(loadedSurface(level,(int)Math.floor(x),to.feet,target,from,to,centerline)&&n.getNavigation().moveTo(x,to.feet,z,speed))return;
            if(offset!=0&&loadedSurface(level,middle,to.feet,target,from,to,centerline)&&n.getNavigation().moveTo(middle+.5,to.feet,z,speed))return;
            if(leader){
                for(int step:new int[]{3,1}){
                    int next=n.getBlockZ()+dir*step, cx=centerline.xAt(next);
                    if(loadedSurface(level,cx,to.feet,next,from,to,centerline)&&n.getNavigation().moveTo(cx+.5,to.feet,next+.5,speed))return;
                }
            }
            n.getNavigation().stop();
        }
    }
}
