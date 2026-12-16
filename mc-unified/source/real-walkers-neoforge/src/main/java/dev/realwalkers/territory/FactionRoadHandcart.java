package dev.realwalkers.territory;

import java.lang.reflect.Method;
import java.util.*;
import com.mojang.logging.LogUtils;
import dev.realwalkers.Walker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Optional Redux bridge. Only native hand-cart attachment and ordinary Walker navigation are used. */
@EventBusSubscriber(modid="realwalkers")
public final class FactionRoadHandcart {
    private static final org.slf4j.Logger LOG=LogUtils.getLogger();
    private static final class Job {
        final Walker walker;final Entity cart;final List<BlockPos> road;final Method puller,setPuller;
        int index,failures; BlockPos target;
        Job(Walker walker,Entity cart,List<BlockPos> road,Method puller,Method setPuller){
            this.walker=walker;this.cart=cart;this.road=road;this.puller=puller;this.setPuller=setPuller;
        }
    }
    private static final Map<UUID,Job> jobs=new HashMap<>();
    private FactionRoadHandcart(){}
    public static boolean ownsMotion(Walker w){return jobs.containsKey(w.getUUID());}
    public static boolean assign(Walker npc,Entity cart,List<BlockPos> route){
        if(!(npc.level() instanceof ServerLevel level)||!level.getServer().isSameThread()||
                cart.level()!=level||!cart.isAlive()||!npc.isAlive()||npc.isPassenger()||
                FactionRoadPedestrians.ownsMotion(npc)||dev.realwalkers.RoadTravelers.ownsMotion(npc)||ownsMotion(npc)||
                !BuiltInRegistries.ENTITY_TYPE.getKey(cart.getType()).toString().equals("astikorcartsredux:hand_cart")||
                npc.distanceToSqr(cart)>9 || route.size()<2||route.size()>10_000||
                !npc.blockPosition().closerThan(route.getFirst(),3))return false;
        var ahead=Vec3.atBottomCenterOf(route.get(1)).subtract(Vec3.atBottomCenterOf(route.getFirst())).multiply(1,0,1);
        if(npc.position().subtract(cart.position()).dot(ahead)<=0)return false;
        for(int j=0;j<route.size();j++){
            var p=route.get(j);
            if(!FactionRoadConstructionData.get(level).done.contains(new ChunkPos(p).toLong())||
               j>0&&p.distSqr(route.get(j-1))>5)return false;
        }
        try{
            var get=cart.getClass().getMethod("getPulling");var set=cart.getClass().getMethod("setPulling",Entity.class);
            if(get.invoke(cart)!=null)return false;
            // The mod's own eligibility check reads carts.hand_cart.pull_animals.
            set.invoke(cart,npc);
            if(get.invoke(cart)!=npc){LOG.warn("Godone handcart requires realwalkers:walker in Redux carts.hand_cart.pull_animals");return false;}
            npc.ensureCatalogSkin();
            jobs.put(npc.getUUID(),new Job(npc,cart,List.copyOf(route),get,set));
            LOG.info("GODONE_HANDCART_NPC_ATTACHED npc={} nodes={} skin={}",npc.getUUID(),route.size(),npc.assignedSkinKey());
            return true;
        }catch(ReflectiveOperationException ex){LOG.warn("Redux handcart interface unavailable",ex);return false;}
    }
    private static boolean advance(ServerLevel level,Job job) throws ReflectiveOperationException {
        var npc=job.walker;var cart=job.cart;var route=job.road;
        if(!npc.isAlive()||!cart.isAlive()||npc.isPassenger()||job.puller.invoke(cart)!=npc||
                npc.distanceToSqr(cart)>16)return false;
        if(dev.realwalkers.CityGateInspection.yields(npc))return true;
        var here=npc.position();int nearest=job.index;double best=Double.POSITIVE_INFINITY;
        for(int j=nearest;j<=Math.min(job.index+9,route.size()-1);j++){
            double d=Vec3.atBottomCenterOf(route.get(j)).subtract(here).horizontalDistanceSqr();
            if(d<best){nearest=j;best=d;}
        }
        job.index=nearest;
        var end=route.getLast();
        if(nearest>=route.size()-2&&end.distToCenterSqr(here.x,here.y+.5,here.z)<1.21){
            LOG.info("GODONE_HANDCART_NPC_ARRIVE npc={} endpoint={}",npc.getUUID(),npc.blockPosition());
            return false;
        }
        var goal=route.get(Math.min(route.size()-1,nearest+3));
        var c=new ChunkPos(goal);
        if(best>16||level.getChunkSource().getChunkNow(c.x,c.z)==null)return false;
        if(!goal.equals(job.target)||npc.getNavigation().isDone()){
            var p=npc.getNavigation().createPath(goal,0);
            if(p==null||!p.canReach()){
                if(++job.failures>=12)return false; // do not drag through anything or repath forever
            }else{
                npc.getNavigation().moveTo(p,.87);job.target=goal;job.failures=0;
            }
        }
        return true;
    }
    private static void finish(Job job){
        job.walker.getNavigation().stop();
        try{if(job.puller.invoke(job.cart)==job.walker)job.setPuller.invoke(job.cart,(Object)null);}
        catch(ReflectiveOperationException ex){LOG.warn("Unable to detach the native handcart",ex);}
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        var server=event.getServer();if(server.getTickCount()%5!=0)return;
        for(var i=jobs.values().iterator();i.hasNext();){
            var job=i.next();
            if(!(job.walker.level() instanceof ServerLevel level)||level.getServer()!=server)continue;
            boolean running=false;
            try{running=advance(level,job);}
            catch(ReflectiveOperationException ex){LOG.warn("Handcart stopped because its native interface changed",ex);}
            if(!running){finish(job);i.remove();}
        }
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event){
        jobs.values().removeIf(job->{if(job.walker.level().getServer()!=event.getServer())return false;finish(job);return true;});
    }
}
