package dev.realwalkers;

import com.mojang.logging.LogUtils;
import dev.realwalkers.camp.NightCampClock;
import dev.realwalkers.camp.NativeCampCooking;
import dev.realwalkers.camp.NativeCampfirePlacement;
import dev.realwalkers.RoadTravelerSocial.Rest;
import dev.realwalkers.RoadTravelerSocial.Seat;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Opt-in authored night rest. No world edits, chunk tickets, or second traffic/path scheduler. */
@EventBusSubscriber(modid="realwalkers")
public final class RoadNightCamp {
    private record Camp(Seat seat,BlockPos watch,BlockPos fire,boolean portable) {}
    private record Group(Camp camp,Walker watcher,Walker guest,int arrivalDeadline,long night) {
        BlockPos target(Walker w){return w==watcher?camp.watch():camp.seat().approach();}
    }
    private static final boolean TRACE=Boolean.getBoolean("godone.roadTravelerSocialProbe");
    private static final String NIGHT="GodoneLastCampNight", MOUNT="GodoneCampNativeSeat", GROUND_SLEEP="GodoneGroundSleep";
    private static final Map<UUID,Group> BY_WALKER=new HashMap<>();
    private static final Map<UUID,Long> PRAY_SINCE=new HashMap<>();
    private static final java.util.Set<UUID> PRAYED=new java.util.HashSet<>();
    private static final Map<Camp,Group> CAMPS=new HashMap<>();
    private static final java.util.Set<Camp> LIT_BY_GROUP=new java.util.HashSet<>();
    private static final org.slf4j.Logger LOG=LogUtils.getLogger();
    private static List<Camp> definitions=List.of();
    private RoadNightCamp() {}

    @SubscribeEvent public static void start(ServerStartedEvent e) {
        definitions=List.of();BY_WALKER.clear();CAMPS.clear();LIT_BY_GROUP.clear();PRAY_SINCE.clear();PRAYED.clear();
        var src=e.getServer().getWorldPath(LevelResource.ROOT).resolve("data/godone-road-night-camps.tsv");
        if(!Files.isRegularFile(src))return;
        try {
            if(Files.size(src)>4096)throw new IllegalArgumentException("camp roster > 4 KiB");
            var configured=new ArrayList<Camp>();
            for(String row:Files.readAllLines(src)) {
                if(row.isBlank()||row.stripLeading().startsWith("#"))continue;
                var f=row.strip().split("\\s+");
                if(f.length!=12||configured.size()>=16)throw new IllegalArgumentException("expected 12 coordinates per camp");
                var p=pos(f,0);var a=pos(f,3);var w=pos(f,6);var fire=pos(f,9);
                if(p.distSqr(a)<1||p.distSqr(a)>2||p.getY()!=a.getY()||
                    w.distSqr(a)<4||w.distSqr(a)>36||fire.distSqr(a)<4||fire.distSqr(a)>36||
                    fire.distSqr(w)<4||fire.distSqr(p)<4||
                    configured.stream().anyMatch(c->c.watch().distSqr(w)<100))
                    throw new IllegalArgumentException("unsafe layout or overlapping authored camps");
                configured.add(new Camp(new Seat(p,a),w,fire,false));
            }
            definitions=List.copyOf(configured);
            if(TRACE)LOG.info("GODONE_ROAD_CAMP ready authored={}",definitions.size());
        }catch(Exception ex){LOG.warn("Godone night camps disabled: invalid authored camp file",ex);}
    }

    private static BlockPos pos(String[] f,int i) {
        int x=Integer.parseInt(f[i]), y=Integer.parseInt(f[i+1]), z=Integer.parseInt(f[i+2]);
        if(x<=-29999984||x>=29999984||z<=-29999984||z>=29999984||y< -4096||y>4096)
            throw new IllegalArgumentException("outside coordinate bounds");
        return new BlockPos(x,y,z);
    }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent e) {
        if(e.getLevel() instanceof ServerLevel&&e.getEntity() instanceof Walker w) {
            var g=BY_WALKER.get(w.getUUID());if(g!=null)release(g,"unloaded");
        }
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e) {
        for(Group g:List.copyOf(CAMPS.values()))release(g,"shutdown");
    }
    static boolean active(Walker w){return BY_WALKER.containsKey(w.getUUID());}
    static boolean night(long dayTime) {
        long phase=Math.floorMod(dayTime,24_000L);
        return phase>=NightCampClock.DUSK;
    }
    private static long nightId(long dayTime){return Math.floorDiv(dayTime,24_000L)+1;}
    static boolean compatible(Social.Relation relation,boolean threat) {
        return !threat&&relation!=Social.Relation.AVOID;
    }
    private static boolean attempted(Walker w,long night){return w.getPersistentData().getLong(NIGHT)==night;}
    private static boolean availableActor(Walker w) {
        // Different travel parties have different overnight habits; don't stop an entire road at sunset.
        return Math.floorMod(w.getUUID().hashCode(),5)!=0 && RoadTravelerSocial.eligible(w)&&!w.isPassenger()&&w.onGround()&&!active(w)&&!RoadTravelerSocial.inOrdinaryRest(w);
    }

    static Rest step(ServerLevel l,Walker w,BlockPos anchor,int tick) {
        if(l!=l.getServer().overworld())return Rest.PASS;
        var g=BY_WALKER.get(w.getUUID());
        if(g!=null)return act(l,w,g,tick);
        if(!night(l.getDayTime())||Math.floorMod(l.getDayTime(),24_000L)>=NightCampClock.BEDTIME||!availableActor(w)||!w.getNavigation().isDone()
           ||attempted(w,nightId(l.getDayTime()))||CAMPS.size()>=3)return Rest.PASS;
        var possibilities=new ArrayList<>(definitions);
        if(w.getMainHandItem().getItem() instanceof BlockItem b && b.getBlock() instanceof CampfireBlock) {
            Camp portable=choosePortable(l,w,anchor);
            if(portable!=null)possibilities.add(0,portable);
        }
        for(Camp c:possibilities) {
            if(CAMPS.containsKey(c)||anchor.distSqr(c.watch())>(c.portable()?144:100)||w.blockPosition().distSqr(c.watch())>(c.portable()?144:64)||!site(l,c))continue;
            if(observedThreat(l,w))continue;
            var others=l.getEntitiesOfClass(Walker.class,w.getBoundingBox().inflate(6,1.5,6),
               q->q!=w&&availableActor(q)&&!attempted(q,nightId(l.getDayTime()))&&w.hasLineOfSight(q));
            for(var friend:others) {
                if(!compatible(Social.plan(w,friend).relation(),observedThreat(l,friend)))continue;
                long night=nightId(l.getDayTime());
                Group pair=new Group(c,w,friend,tick+210,night);
                CAMPS.put(c,pair);BY_WALKER.put(w.getUUID(),pair);BY_WALKER.put(friend.getUUID(),pair);
                // Limit to one attempt per camper per night; fleeing isn't followed by immediate re-mount.
                w.getPersistentData().putLong(NIGHT,night);friend.getPersistentData().putLong(NIGHT,night);
                if(TRACE)LOG.info("GODONE_ROAD_CAMP pair watcher={} guest={} pos={}",w.getUUID(),friend.getUUID(),c.watch());
                return act(l,w,pair,tick);
            }
        }
        return Rest.PASS;
    }

    private static Rest act(ServerLevel l,Walker w,Group g,int tick) {
        if(g.night()!=nightId(l.getDayTime())||!night(l.getDayTime())||!RoadTravelerSocial.eligible(w)||observedThreat(l,w)||!usableFloor(l,g.camp().watch())){
            release(g,"morning_or_danger");return Rest.WAIT;
        }
        BlockPos target=g.target(w);var nav=w.getNavigation();
        if(w.position().distanceToSqr(Vec3.atBottomCenterOf(target))<=.65) {
            nav.stop();
            if (Math.floorMod(l.getDayTime(),24_000L)>=NightCampClock.BEDTIME
                && sleepClear(l,w,target, g.camp().fire())) {
                if (!w.getPersistentData().getBoolean(GROUND_SLEEP)) {
                    unmount(w);
                    w.setYRot(toward(target,g.camp().fire()).toYRot());
                    w.setYBodyRot(w.getYRot());
                    w.setYHeadRot(w.getYRot());
                    w.setPose(Pose.SLEEPING);
                    w.getPersistentData().putBoolean(GROUND_SLEEP,true);
                    if(TRACE)LOG.info("GODONE_ROAD_CAMP_GROUND_SLEEP actor={} pos={}",w.getUUID(),target);
                }
                return Rest.WAIT;
            }
            var other=w==g.watcher()?g.guest():g.watcher();
            boolean ready=other.position().distanceToSqr(Vec3.atBottomCenterOf(g.target(other)))<=3.5;
            if(g.camp().portable()&&w==g.watcher()&&ready&&!LIT_BY_GROUP.contains(g.camp())
                    &&NativeCampfirePlacement.place(l,w,InteractionHand.MAIN_HAND,g.camp().fire(),toward(target,g.camp().fire()))) {
                LIT_BY_GROUP.add(g.camp());
                if(TRACE)LOG.info("GODONE_ROAD_CAMP_PORTABLE_PLACED actor={} pos={}",w.getUUID(),g.camp().fire());
            }
            if (ready && Math.floorMod(l.getDayTime(),24_000L)>=NightCampClock.NIGHT
                    && Math.floorMod(l.getDayTime(),24_000L)<NightCampClock.BEDTIME
                    && !PRAYED.contains(w.getUUID()) && !w.getPersistentData().getString("GodoneDeity").isBlank()) {
                long began=PRAY_SINCE.computeIfAbsent(w.getUUID(),unused->l.getGameTime());
                if (l.getGameTime()-began<40) {
                    if(w.isPassenger())unmount(w);
                    w.setShiftKeyDown(true);
                    return Rest.WAIT;
                }
                PRAY_SINCE.remove(w.getUUID());
                PRAYED.add(w.getUUID());
                w.setShiftKeyDown(false);
                if(RoadPrayerWard.start(l,w)&&TRACE)
                    LOG.info("GODONE_ROAD_CAMP_PRAYER actor={} pos={}",w.getUUID(),w.position());
            }
            if(w==g.watcher()) {
                if (ready && tick % 20 == 0 && Math.floorMod(l.getDayTime(),24_000L)>=NightCampClock.NIGHT
                        && Math.floorMod(l.getDayTime(),24_000L)<NightCampClock.BEDTIME) {
                    var cooked=NativeCampCooking.tryCook(l,w,InteractionHand.MAIN_HAND,g.camp().fire(),
                        ()->LIT_BY_GROUP.contains(g.camp()));
                    if(TRACE&&cooked==NativeCampCooking.Result.STARTED)
                        LOG.info("GODONE_ROAD_CAMP_NATIVE_COOK actor={} pos={}",w.getUUID(),g.camp().fire());
                }
                // A standing watch turns toward alternating forest sectors, not the traffic centreline.
                double phase=(tick/30L%8)*Math.PI/4;
                w.getLookControl().setLookAt(w.getX()+Math.cos(phase)*6,w.getEyeY(),w.getZ()+Math.sin(phase)*6,40,25);
            } else if(!g.camp().portable() && ready && RoadTravelerSocial.mount(l,g.camp().seat(),w)) {
                w.getPersistentData().putBoolean(MOUNT,true);
                var fire=l.getBlockState(g.camp().fire());
                if(fire.getBlock() instanceof CampfireBlock && !fire.getValue(CampfireBlock.LIT) && !fire.getValue(CampfireBlock.WATERLOGGED)){
                    if(l.setBlockAndUpdate(g.camp().fire(),fire.setValue(CampfireBlock.LIT,true)))LIT_BY_GROUP.add(g.camp());
                }
                if(TRACE)LOG.info("GODONE_ROAD_CAMP sitting actor={} nativeSeat={}",w.getUUID(),w.getVehicle().getType());
            }
            if(tick>g.arrivalDeadline() && (!ready || !g.camp().portable() && !g.guest().getPersistentData().getBoolean(MOUNT)))
                release(g,ready?"seat_unavailable":"companion_missing");
            return Rest.WAIT;
        }
        if(tick>g.arrivalDeadline()||!usableFloor(l,target)){release(g,"approach_failed");return Rest.WAIT;}
        if(!nav.isDone())return Rest.WAIT;
        var path=nav.createPath(target,0);
        if(path!=null&&path.canReach()) {
            boolean leftRoad=false;
            for(int i=0;i<path.getNodeCount();i++){
                var p=path.getNodePos(i);
                boolean onRoad=RoadTravelerSocial.highwayDistanceSq(p)<6.25;
                if(!onRoad)leftRoad=true;
                if(!l.hasChunkAt(p)||p.distSqr(target)>196||leftRoad&&onRoad){
                    release(g,"unsafe_path");return Rest.PATH;
                }
            }
            if(nav.moveTo(path,.67))return Rest.PATH;
        }
        release(g,"unreachable");return Rest.PATH;
    }

    @SubscribeEvent public static void tick(EntityTickEvent.Post e) {
        if(!(e.getEntity() instanceof Walker w)||!(w.level() instanceof ServerLevel l))return;
        var persistent=w.getPersistentData();
        var g=BY_WALKER.get(w.getUUID());
        if(g==null)wake(w);
        if(persistent.getBoolean(MOUNT)&&g==null)unmount(w);
        if(g!=null && (w.tickCount%10==0) && (g.night()!=nightId(l.getDayTime())||!night(l.getDayTime())||
            !RoadTravelerSocial.eligible(w)||w.level()!=g.watcher().level()||w.level()!=g.guest().level()||observedThreat(l,w)||
            w==g.guest()&&persistent.getBoolean(MOUNT)&&!RoadTravelerSocial.isNativeSeat(w.getVehicle())))
            release(g,"morning_danger_or_mount_lost");
    }
    private static Direction toward(BlockPos from,BlockPos to) {
        int dx=to.getX()-from.getX(), dz=to.getZ()-from.getZ();
        return Math.abs(dx)>Math.abs(dz)?(dx>0?Direction.EAST:Direction.WEST)
            :(dz>0?Direction.SOUTH:Direction.NORTH);
    }
    private static boolean sleepClear(ServerLevel l, Walker w, BlockPos feet, BlockPos fire) {
        Direction d=toward(feet,fire);
        BlockPos head=feet.relative(d);
        return usableFloor(l,feet)&&usableFloor(l,head)
            &&RoadTravelerSocial.highwayDistanceSq(feet)>=16&&RoadTravelerSocial.highwayDistanceSq(head)>=16
            &&l.getEntities(w, new net.minecraft.world.phys.AABB(head).inflate(.15),
                e-> e instanceof Walker && e.getPersistentData().getBoolean(GROUND_SLEEP)).isEmpty();
    }
    private static void wake(Walker w) {
        if(w.getPersistentData().getBoolean(GROUND_SLEEP)) {
            w.getPersistentData().remove(GROUND_SLEEP);
            if (w.getPose()==Pose.SLEEPING && w.getSleepingPos().isEmpty()) w.setPose(Pose.STANDING);
            if(TRACE)LOG.info("GODONE_ROAD_CAMP_GROUND_WAKE actor={}",w.getUUID());
        }
    }
    private static void unmount(Walker w) {
        if(w.getPersistentData().getBoolean(MOUNT)&&RoadTravelerSocial.isNativeSeat(w.getVehicle()))w.stopRiding();
        w.getPersistentData().remove(MOUNT);
    }
    private static void release(Group g,String reason) {
        if(!CAMPS.remove(g.camp(),g))return;
        if(LIT_BY_GROUP.remove(g.camp())&&g.watcher().level() instanceof ServerLevel l&&l.hasChunkAt(g.camp().fire())){
            if(g.camp().portable())NativeCampfirePlacement.finish(l,g.watcher(),g.camp().fire());
            else {
                var fire=l.getBlockState(g.camp().fire());
                if(fire.getBlock() instanceof CampfireBlock && fire.getValue(CampfireBlock.LIT))
                    l.setBlockAndUpdate(g.camp().fire(),fire.setValue(CampfireBlock.LIT,false));
            }
        }
        for(var w:List.of(g.watcher(),g.guest())) {
            BY_WALKER.remove(w.getUUID(),g);RoadPrayerWard.stop(w);
            if(PRAY_SINCE.remove(w.getUUID())!=null)w.setShiftKeyDown(false);PRAYED.remove(w.getUUID());
            wake(w);unmount(w);w.getNavigation().stop();
        }
        if(TRACE)LOG.info("GODONE_ROAD_CAMP leave watcher={} guest={} reason={}",g.watcher().getUUID(),g.guest().getUUID(),reason);
    }
    private static boolean observedThreat(ServerLevel l,Walker w) {
        return !l.getEntitiesOfClass(Mob.class,w.getBoundingBox().inflate(9,3,9),mob->
            mob!=w&&mob.isAlive()&&(mob.getType().getCategory()==MobCategory.MONSTER||mob.getTarget()==w)
                &&w.hasLineOfSight(mob)).isEmpty();
    }
    private static Camp choosePortable(ServerLevel level,Walker actor,BlockPos anchor) {
        if(RoadTravelers.registeredRoad().isEmpty() || (actor.tickCount+(actor.getId()&7))%3!=0)return null;
        for(int radius:new int[]{7,9})for(Direction side:Direction.Plane.HORIZONTAL) {
            BlockPos seed=anchor.relative(side,radius);
            for(int dy:new int[]{0,1,-1}) {
                BlockPos fire=seed.offset(0,dy,0);
                BlockPos watcher=fire.relative(side,2);
                BlockPos guest=fire.relative(side.getClockWise(),2).relative(side);
                Camp c=new Camp(new Seat(guest,guest),watcher,fire,true);
                if(actor.blockPosition().distSqr(watcher)>144 || !site(level,c))continue;
                if(CAMPS.keySet().stream().anyMatch(old->old.fire().distSqr(c.fire())<144))continue;
                return c;
            }
        }
        return null;
    }
    private static boolean site(ServerLevel l,Camp c) {
        if(c.portable())return usableFloor(l,c.watch())&&usableFloor(l,c.seat().approach())&&usableFloor(l,c.fire())
            &&l.getBlockState(c.fire()).isAir()
            &&RoadTravelerSocial.highwayDistanceSq(c.watch())>=36
            &&RoadTravelerSocial.highwayDistanceSq(c.seat().approach())>=36
            &&RoadTravelerSocial.highwayDistanceSq(c.fire())>=36;
        return usableFloor(l,c.watch())&&RoadTravelerSocial.available(l,c.seat())&&
            l.hasChunkAt(c.fire())&&l.getWorldBorder().isWithinBounds(c.fire())&&
            l.getBlockState(c.fire()).getBlock() instanceof CampfireBlock&&
            RoadTravelerSocial.highwayDistanceSq(c.watch())>=16&&RoadTravelerSocial.highwayDistanceSq(c.seat().block())>=16&&
            RoadTravelerSocial.highwayDistanceSq(c.seat().approach())>=12.25&&RoadTravelerSocial.highwayDistanceSq(c.fire())>=16;
    }
    private static boolean usableFloor(ServerLevel l,BlockPos p) {
        return l.hasChunkAt(p)&&!l.isOutsideBuildHeight(p.above())&&!l.isOutsideBuildHeight(p.below())&&
            l.getWorldBorder().isWithinBounds(p)&&l.getBlockState(p.below()).isFaceSturdy(l,p.below(),Direction.UP)&&
            l.getBlockState(p).getCollisionShape(l,p).isEmpty()&&l.getBlockState(p.above()).getCollisionShape(l,p.above()).isEmpty()&&
            l.getFluidState(p).isEmpty()&&l.getFluidState(p.above()).isEmpty();
    }
}
