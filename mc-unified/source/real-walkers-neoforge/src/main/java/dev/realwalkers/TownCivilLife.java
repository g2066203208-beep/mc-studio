package dev.realwalkers;

import java.util.*;
import dev.realwalkers.work.WorkerInventory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

/** Optional civic activity for idle local residents; dedicated jobs always have priority. */
@EventBusSubscriber(modid="realwalkers")
public final class TownCivilLife {
    private TownCivilLife(){}
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final Map<UUID,Routine> ACTIVE=new HashMap<>();
    private static final Map<ServerLevel,Budget> BUDGETS=new WeakHashMap<>();
    private static final int MAX_PATHS_PER_TICK=2;
    enum Activity { PREPARE, ERRAND, MEAL, AFTERNOON, SOCIAL, SHELTER }
    record Destination(BlockPos stand,BlockPos station) {}
    static final class Routine {Activity type; Destination goal; long retry; boolean acted; Path path;}
    static final class Budget {long tick=Long.MIN_VALUE; int used;}
    static Activity activity(long clock,int stagger){
        long t=Math.floorMod(clock-stagger,24000);
        if(t<1000 || t>=13600)return Activity.SHELTER;
        if(t<2200)return Activity.PREPARE;
        if(t<5800)return Activity.ERRAND;
        if(t<7100)return Activity.MEAL;
        if(t<10800)return Activity.AFTERNOON;
        return Activity.SOCIAL;
    }
    private static boolean local(ServerLevel l,BlockPos p,String city){
        return l.hasChunkAt(p)&&l.isPositionEntityTicking(p)&&l.getWorldBorder().isWithinBounds(p)
                &&city.equals(SettlementMap.get(l).settlementAt(new ChunkPos(p)).orElse(""));
    }
    private static boolean stand(ServerLevel l,BlockPos p,String city){
        return local(l,p,city)&&l.isEmptyBlock(p)&&l.isEmptyBlock(p.above())&&l.getFluidState(p).isEmpty()
                &&l.getBlockState(p.below()).isFaceSturdy(l,p.below(),Direction.UP);
    }
    private static boolean observed(ServerLevel l,Walker w){return l.getNearestPlayer(w,48)!=null;}
    private static boolean budget(ServerLevel l,long now){
        var b=BUDGETS.computeIfAbsent(l,k->new Budget());if(b.tick!=now){b.tick=now;b.used=0;}
        if(b.used>=MAX_PATHS_PER_TICK)return false;b.used++;return true;
    }
    private static boolean craftHere(ServerLevel l,Walker w,BlockPos p){
        if(!l.hasChunkAt(p)||!l.getBlockState(p).is(Blocks.CRAFTING_TABLE)
           ||!p.closerToCenterThan(w.getEyePosition(),3.6))return false;
        var hit=l.clip(new ClipContext(w.getEyePosition(),Vec3.atCenterOf(p),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,w));
        return hit.getType()==HitResult.Type.BLOCK&&hit.getBlockPos().equals(p);
    }
    /** Actual vanilla bread at an existing table, using the resident's own backpack only. */
    public static boolean bakeAtWork(Walker w,ServerLevel l,BlockPos work){
        if(!((Object)w instanceof WorkerInventory worker)||!w.getMainHandItem().isEmpty()||w.isUsingItem())return false;
        var bag=worker.realwalkersWorkInventory();
        if(bag.countItem(Items.WHEAT)<3||bag.countItem(Items.BREAD)>=3)return false;
        BlockPos table=null;
        for(var d:Direction.Plane.HORIZONTAL)if(craftHere(l,w,work.relative(d))){table=work.relative(d);break;}
        if(table==null&&craftHere(l,w,work))table=work;
        if(table==null)return false;
        int dest=-1;
        for(int i=0;i<bag.getContainerSize();i++){
            var q=bag.getItem(i);
            if(q.isEmpty()||(ItemStack.isSameItemSameComponents(q,new ItemStack(Items.BREAD))&&q.getCount()<q.getMaxStackSize())){dest=i;break;}
        }
        if(dest<0)return false;
        int wheat=3;
        for(int i=0;i<bag.getContainerSize()&&wheat>0;i++){
            var q=bag.getItem(i);if(q.is(Items.WHEAT))wheat-=bag.removeItem(i,wheat).getCount();
        }
        if(wheat!=0)throw new IllegalStateException("resident wheat changed on server thread");
        bag.setItem(dest,new ItemStack(Items.BREAD,bag.getItem(dest).getCount()+1));bag.setChanged();
        w.getLookControl().setLookAt(table.getX()+.5,table.getY()+.5,table.getZ()+.5);
        w.swing(InteractionHand.MAIN_HAND);
        LOG.info("GODONE_CIVIL_WORK resident={} task=BAKE table={}",w.getUUID(),table);return true;
    }
    private static boolean meal(Walker w){
        if(!( (Object)w instanceof WorkerInventory worker)||!w.getMainHandItem().isEmpty()||w.isUsingItem())return false;
        var bag=worker.realwalkersWorkInventory();
        for(int i=0;i<bag.getContainerSize();i++){
            var q=bag.getItem(i);if(q.isEmpty()||!q.has(DataComponents.FOOD))continue;
            w.setItemInHand(InteractionHand.MAIN_HAND,bag.removeItem(i,1));w.startUsingItem(InteractionHand.MAIN_HAND);
            LOG.info("GODONE_CIVIL_MEAL resident={} item={}",w.getUUID(),q.getItem());return true;
        }
        return false;
    }
    static List<BlockPos> offsets(BlockPos origin,int seed){
        var points=new ArrayList<BlockPos>(16);
        // Deterministic local sample; no city identifiers, coordinates or forced terrain loads.
        for(int i=0;i<16;i++){
            int x=Math.floorMod(seed+i*11,23)-11,z=Math.floorMod(seed*3+i*7,23)-11;
            points.add(origin.offset(x,0,z));
        }
        return points;
    }
    private static Destination choose(ServerLevel l,Walker w,String city,Activity a,int seed){
        BlockPos center=w.blockPosition();
        var points=offsets(center,seed);
        Destination best=null;
        for(var horizontal:points)for(int y:new int[]{0,-1,1}){
            var p=horizontal.above(y);
            if(p.distSqr(center)<9||!stand(l,p,city))continue;
            var floor=l.getBlockState(p.below());
            boolean paved=floor.is(Blocks.BRICKS)||floor.is(Blocks.STONE_BRICKS)||floor.is(Blocks.ANDESITE)
                ||floor.is(Blocks.COBBLESTONE)||floor.is(Blocks.DIRT_PATH)||floor.is(Blocks.GRAVEL)
                ||floor.is(Blocks.POLISHED_ANDESITE)||floor.is(Blocks.DEEPSLATE_BRICKS);
            if(a==Activity.SHELTER){
                if(!l.canSeeSky(p))return new Destination(p,null);
                continue;
            }
            if(a==Activity.PREPARE||a==Activity.AFTERNOON){
                for(var d:Direction.Plane.HORIZONTAL){
                    var q=p.relative(d);
                    if(l.hasChunkAt(q)&&l.getBlockState(q).is(Blocks.CRAFTING_TABLE))return new Destination(p,q);
                }
            }
            if(paved&&best==null)best=new Destination(p,null);
        }
        return best;
    }
    private static boolean availableForGreeting(Walker w){
        return w.getNavigation().isDone()&&!w.isLawfullyRestrained()&&w.describe().startsWith("idle")
            &&!w.getPersistentData().contains("GodoneTownDay")&&!CityGateGuards.ownsMotion(w)&&!CityGateInspection.yields(w)
            &&!CityPatrols.ownsMotion(w)&&!RoadTravelers.ownsMotion(w)&&!FactionNightCamp.ownsMotion(w)
            &&!dev.realwalkers.shelf.NativeShelfRefill.ownsMotion(w)
            &&!dev.realwalkers.territory.FactionRoadPedestrians.ownsMotion(w)
            &&!dev.realwalkers.territory.FactionRoadHandcart.ownsMotion(w)
            &&!dev.realwalkers.territory.NpcPhysicalShopping.ownsMotion(w)
            &&!dev.realwalkers.territory.NpcShelfRestock.ownsMotion(w)&&!WantedSightWatch.isPolice(w);
    }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent e){
        if(e.getLevel() instanceof ServerLevel&&e.getEntity() instanceof Walker w)ACTIVE.remove(w.getUUID());
    }
    /** Only cancel the path we actually started; a higher-priority job may already own navigation. */
    static void release(Walker w){
        var r=ACTIVE.get(w.getUUID());if(r==null||r.goal==null)return;
        if(r.path!=null&&w.getNavigation().getPath()==r.path)w.getNavigation().stop();
        r.path=null;r.goal=null;r.retry=w.level().getGameTime()+80;
    }
    static boolean step(Walker w,ServerLevel l){
        if(w.isRemoved()||!w.isAlive()||w.isPassenger()||w.getTarget()!=null||w.isSleeping()
           ||dev.realwalkers.shelf.NativeShelfRefill.ownsMotion(w)
           ||dev.realwalkers.territory.NpcPhysicalShopping.ownsMotion(w)||WantedSightWatch.isPolice(w)
           ||w.isDuelParticipant()||w.greetingActive()||w.getPersistentData().contains("GodoneTownDay")
           ||!w.describe().startsWith("idle")||w.social.faction.isBlank()){release(w);return false;}
        var existing=ACTIVE.get(w.getUUID());
        int stagger=Math.floorMod(w.getUUID().hashCode(),400);
        long now=l.getGameTime();
        if(Math.floorMod(now+stagger,20)!=0)return existing!=null&&existing.goal!=null;
        if(!observed(l,w)||!local(l,w.blockPosition(),w.social.faction)){
            release(w);
            return false;
        }
        var r=ACTIVE.computeIfAbsent(w.getUUID(),k->new Routine());
        var type=activity(l.getDayTime(),stagger);
        if(r.type!=type){
            release(w);
            r.type=type;r.goal=null;r.retry=now;r.acted=false;
        }
        if(r.acted)return false;
        if(type==Activity.MEAL&&meal(w)){r.acted=true;return true;}
        if(r.goal!=null){
            if(!stand(l,r.goal.stand(),w.social.faction)||w.getNavigation().getPath()!=r.path&&!w.getNavigation().isDone()){
                release(w);return false;
            }
            if(r.goal.stand().closerToCenterThan(w.position(),1.1)){
                if(w.getNavigation().getPath()==r.path)w.getNavigation().stop();
                if(r.goal.station()!=null)bakeAtWork(w,l,r.goal.stand());
                if(type==Activity.SOCIAL){
                    var peers=l.getEntitiesOfClass(Walker.class,w.getBoundingBox().inflate(3,1,3),v->v!=w&&v.isAlive()
                        &&w.social.faction.equals(v.social.faction)&&!v.isSleeping()&&!v.isPassenger());
                    for(var peer:peers){
                        if(!w.hasLineOfSight(peer))continue;
                        if(now>=w.social.nextEncounter&&now>=peer.social.nextEncounter&&availableForGreeting(peer)
                            &&Greeting.canPair(w,peer)&&Greeting.begin(w,peer,Social.plan(w,peer),true))break;
                        w.getLookControl().setLookAt(peer,25,25);
                    }
                }
                LOG.info("GODONE_CIVIL_ARRIVE resident={} phase={} destination={}",w.getUUID(),type,r.goal.stand());
                r.goal=null;r.path=null;r.acted=true;return false;
            }
            if(!w.getNavigation().isDone())return true;
            release(w);return false;
        }
        if(r.retry>now||!budget(l,now))return false;
        var d=choose(l,w,w.social.faction,type,stagger+(int)(now/80));
        r.retry=now+80;
        if(d==null)return false;
        var nav=w.getNavigation();var p=nav.createPath(d.stand(),0);
        if(p==null||!p.canReach())return false;
        for(int i=0;i<p.getNodeCount();i++)if(!local(l,p.getNodePos(i),w.social.faction))return false;
        if(!nav.moveTo(p,.78))return false;
        r.goal=d;r.path=nav.getPath();return true;
    }
}
