package dev.realwalkers;

import com.mojang.logging.LogUtils;
import dev.realwalkers.encounter.PrisonerEscort;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

/** Small real-social actions for otherwise independently scheduled travelers. */
@EventBusSubscriber(modid="realwalkers")
public final class RoadTravelerSocial {
    public enum Rest { PASS, WAIT, PATH }
    record Seat(BlockPos block,BlockPos approach) {}
    private record Detour(Seat seat,int until) {}
    private static final String REST_UNTIL="GodoneRoadRestUntil";
    private static final String NEXT_REST="GodoneRoadNextRest";
    private static final String LAST_GREETING="GodoneRoadLastGreeting";
    private static final String SEAT_ENTITY="com.simibubi.create.content.contraptions.actors.seat.SeatEntity";
    private static final Map<UUID,Detour> DETOURS=new HashMap<>();
    private static final org.slf4j.Logger LOG=LogUtils.getLogger();
    private static final boolean TRACE=Boolean.getBoolean("godone.roadTravelerSocialProbe");
    private static List<Seat> seats=List.of();
    private static Method occupied, sit;
    private RoadTravelerSocial() {}

    @SubscribeEvent public static void start(ServerStartedEvent event) {
        clear();
        if(!ModList.get().isLoaded("create"))return;
        var file=event.getServer().getWorldPath(LevelResource.ROOT).resolve("data/godone-road-rest-seats.tsv");
        try {
            var source=Class.forName("com.simibubi.create.content.contraptions.actors.seat.SeatBlock");
            occupied=source.getMethod("isSeatOccupied",Level.class,BlockPos.class);
            sit=source.getMethod("sitDown",Level.class,BlockPos.class,Entity.class);
            if(!Files.isRegularFile(file))return;
            if(Files.size(file)>4096)throw new IllegalArgumentException("rest roster > 4 KiB");
            var validated=new ArrayList<Seat>();
            for(String row:Files.readAllLines(file)) {
                if(row.isBlank()||row.stripLeading().startsWith("#"))continue;
                String[] fields=row.strip().split("\\s+");
                if(fields.length!=6 || validated.size()>=24)throw new IllegalArgumentException("expected up to 24 rows of 6 coordinates");
                int[] v=new int[6];for(int i=0;i<6;i++)v[i]=Integer.parseInt(fields[i]);
                var p=new BlockPos(v[0],v[1],v[2]);var a=new BlockPos(v[3],v[4],v[5]);
                if(!(-29999984<p.getX()&&p.getX()<29999984&&-29999984<p.getZ()&&p.getZ()<29999984)
                    || a.distSqr(p)>2 || a.distSqr(p)<1 || a.getY()!=p.getY()
                    || validated.stream().anyMatch(x->x.block.equals(p) || x.approach.equals(a)))
                    throw new IllegalArgumentException("out of world, repeated, or nonadjacent rest point");
                validated.add(new Seat(p,a));
            }
            seats=List.copyOf(validated);
            if(TRACE)LOG.info("GODONE_ROAD_SOCIAL ready authoredSeats={}",seats.size());
        } catch(Exception|LinkageError ex) { clear();LOG.warn("Godone authored roadside rests disabled",ex); }
    }

    @SubscribeEvent public static void stop(ServerStoppingEvent event) { clear(); }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent e) {
        if(e.getLevel() instanceof ServerLevel && e.getEntity() instanceof Walker w)DETOURS.remove(w.getUUID());
    }
    private static void clear(){seats=List.of();DETOURS.clear();occupied=null;sit=null;}

    static boolean eligible(Walker w) {
        return w.level() instanceof ServerLevel level && w.isAlive() && !w.isRemoved() && !w.isNoAi() && RoadTravelers.ownsMotion(w) &&
            !PrisonerEscort.isCaptive(level,w.getUUID()) &&
            "foot".equals(w.getPersistentData().getString(RoadTravelers.MODE)) && !w.isInWater()
            && w.getTarget()==null && !w.greetingActive() && !w.isDuelParticipant() && !Handholding.active(w);
    }

    @SubscribeEvent public static void actorTick(EntityTickEvent.Post e) {
        if(!(e.getEntity() instanceof Walker w)||!(w.level() instanceof ServerLevel level)||!RoadTravelers.ownsMotion(w))return;
        long now=level.getGameTime();
        var tag=w.getPersistentData();
        long until=tag.getLong(REST_UNTIL);
        if(until!=0 && (now>=until||w.getVehicle()==null||!eligible(w))) {
            if(isNativeSeat(w.getVehicle()))w.stopRiding();
            tag.remove(REST_UNTIL);
            if(TRACE)LOG.info("GODONE_ROAD_SOCIAL rest_end actor={} passenger={}",w.getUUID(),w.isPassenger());
        }
        if(RoadNightCamp.active(w)||(w.tickCount+(w.getId()&31))%20!=0||!eligible(w)||w.isPassenger()||!w.onGround())return;
        long before=tag.getLong(LAST_GREETING);
        if((before!=0 && now-before<360L)||w.greetingGesture()!=SocialGesture.NONE &&
            now-w.greetingWaveAt()<w.greetingGesture().ticks+12)return;
        // Near, visible player in the facing quarter, or visible nearby fellow traveler.
        for(var player:level.players()) {
            if(player.isSpectator() || !faceAndSee(w,player))continue;
            greet(w,SocialGesture.WAVE,now,"player");return;
        }
        var others=level.getEntitiesOfClass(Walker.class,w.getBoundingBox().inflate(5,2,5),
            a->a!=w && eligible(a)&&!a.isPassenger() && faceAndSee(w,a));
        for(Walker partner:others) {
            if(w.getId()>partner.getId())continue;
            var plan=Social.plan(w,partner);
            long last=partner.getPersistentData().getLong(LAST_GREETING);
            if(plan.relation()==Social.Relation.AVOID||last!=0&&now-last<360L)continue;
            if(partner.getPersistentData().getString(RoadTravelers.TRIP)
                .equals(tag.getString(RoadTravelers.TRIP)))continue; // no recurring greetings to own companion
            greet(w,plan.lead(),now,"traveler");
            if(faceAndSee(partner,w))greet(partner,plan.reply(),now+4,"reply");
            return;
        }
    }

    private static boolean faceAndSee(Walker actor, Entity other) {
        Vec3 delta=other.position().subtract(actor.position());
        return delta.lengthSqr()>=1 && delta.lengthSqr()<=30.25 && Math.abs(delta.y)<=1.3
            && delta.normalize().dot(Vec3.directionFromRotation(0,actor.getYRot()))>=.15
            && actor.hasLineOfSight(other);
    }

    private static void greet(Walker w,SocialGesture g,long time,String reason) {
        if(g==SocialGesture.NONE)return;
        w.getPersistentData().putLong(LAST_GREETING,time);
        w.setGesture(time,g);
        if(TRACE)LOG.info("GODONE_ROAD_SOCIAL gesture actor={} gesture={} reason={}",w.getUUID(),g,reason);
    }

    /** Called inside the scheduler path budget, before changing the road index or giving new travel goals. */
    public static Rest rest(ServerLevel level,Walker actor,BlockPos anchor,int tick) {
        var night=RoadNightCamp.step(level,actor,anchor,tick);
        if(night!=Rest.PASS)return night;
        if(seats.isEmpty()||level!=level.getServer().overworld())return Rest.PASS;
        var nativeNav=actor.getNavigation(); UUID id=actor.getUUID();
        Detour d=DETOURS.get(id);
        if(d!=null) {
            var seat=d.seat();
            if(!eligible(actor)||d.until()<tick||!available(level,seat)) {
                DETOURS.remove(id);nativeNav.stop();cooldown(actor,level.getGameTime());return Rest.WAIT;
            }
            if(actor.position().distanceToSqr(Vec3.atBottomCenterOf(seat.approach())) <= .75 &&
                actor.position().distanceToSqr(Vec3.atBottomCenterOf(seat.block()))<=2.7) {
                DETOURS.remove(id);nativeNav.stop();cooldown(actor,level.getGameTime());
                try {
                    sit.invoke(null,level,seat.block(),actor);
                    if(isNativeSeat(actor.getVehicle())) {
                        actor.getPersistentData().putLong(REST_UNTIL,level.getGameTime()+60+level.random.nextInt(36));
                        if(TRACE)LOG.info("GODONE_ROAD_SOCIAL rest_start actor={} pos={}",id,seat.block());
                    }
                } catch(ReflectiveOperationException|LinkageError ex) {LOG.warn("Godone native seat failed",ex);clear();}
                return Rest.WAIT;
            }
            if(nativeNav.isDone()){DETOURS.remove(id);cooldown(actor,level.getGameTime());}
            return Rest.WAIT;
        }
        if(!eligible(actor)||!nativeNav.isDone()||!actor.onGround()
            ||actor.getPersistentData().getLong(NEXT_REST)>level.getGameTime())return Rest.PASS;
        if(DETOURS.size()>=8)return Rest.PASS;
        for(Seat seat:seats) {
            if(anchor.distSqr(seat.block())>100 || actor.blockPosition().distSqr(seat.approach())>81 ||
                highwayDistanceSq(seat.block())<12.25 || highwayDistanceSq(seat.approach())<9.0 ||
                !available(level,seat)||DETOURS.values().stream().anyMatch(x->x.seat().equals(seat)))continue;
            cooldown(actor,level.getGameTime());
            var path=nativeNav.createPath(seat.approach(),0);
            if(path==null||!path.canReach())return Rest.PATH;
            for(int i=0;i<path.getNodeCount();i++){
                var node=path.getNodePos(i);
                if(!level.hasChunkAt(node)||highwayDistanceSq(node)<6.25 || node.distSqr(seat.approach())>144)return Rest.PATH;
            }
            if(nativeNav.moveTo(path,.70)) {
                DETOURS.put(id,new Detour(seat,tick+160));
                if(TRACE)LOG.info("GODONE_ROAD_SOCIAL rest_approach actor={} pos={}",id,seat.approach());
            }
            return Rest.PATH;
        }
        return Rest.PASS;
    }

    static boolean inOrdinaryRest(Walker actor) {
        return DETOURS.containsKey(actor.getUUID())||actor.getPersistentData().getLong(REST_UNTIL)!=0;
    }

    static boolean mount(ServerLevel level,Seat seat,Walker actor) {
        if(!available(level,seat))return false;
        try {
            sit.invoke(null,level,seat.block(),actor);
            return isNativeSeat(actor.getVehicle());
        } catch(ReflectiveOperationException|LinkageError ex) {
            LOG.warn("Godone native camp seat failed",ex);return false;
        }
    }

    private static void cooldown(Walker a,long now){a.getPersistentData().putLong(NEXT_REST,now+1500);}
    static boolean isNativeSeat(Entity v){return v!=null&&v.getClass().getName().equals(SEAT_ENTITY);}
    static boolean available(ServerLevel level,Seat seat) {
        BlockPos p=seat.block(),a=seat.approach();
        if(sit==null||occupied==null||level.isOutsideBuildHeight(p.above(2))||level.isOutsideBuildHeight(a.below())||
            !level.hasChunkAt(p)||!level.hasChunkAt(a)||!level.getWorldBorder().isWithinBounds(p)||
            !level.getWorldBorder().isWithinBounds(a)||!level.getFluidState(p).isEmpty()||
            !clearSpace(level,p.above())||!clearSpace(level,p.above(2))||
            !clearSpace(level,a)||!clearSpace(level,a.above())||
            !level.getBlockState(a.below()).isFaceSturdy(level,a.below(),net.minecraft.core.Direction.UP))return false;
        var key=BuiltInRegistries.BLOCK.getKey(level.getBlockState(p).getBlock());
        if(!"create".equals(key.getNamespace())||!key.getPath().endsWith("_seat"))return false;
        try {return !(Boolean)occupied.invoke(null,level,p);}
        catch(ReflectiveOperationException|LinkageError ex){LOG.warn("Godone native seat check failed",ex);clear();return false;}
    }
    private static boolean clearSpace(ServerLevel l,BlockPos p) {
        return l.getFluidState(p).isEmpty()&&l.getBlockState(p).getCollisionShape(l,p).isEmpty();
    }

    static double highwayDistanceSq(BlockPos pos) {
        double best=Double.MAX_VALUE;
        BlockPos previous=null;
        for(BlockPos p:RoadTravelers.registeredRoad()) {
            BlockPos a=previous==null?p:previous;
            previous=p;
            if(pos.getY()<Math.min(a.getY(),p.getY())-3 || pos.getY()>Math.max(a.getY(),p.getY())+3)continue;
            best=Math.min(best,segmentDistanceSq(pos.getX(),pos.getZ(),a.getX(),a.getZ(),p.getX(),p.getZ()));
            if(best<=.01)break;
        }
        return best;
    }

    static double segmentDistanceSq(double x,double z,double x0,double z0,double x1,double z1) {
        double dx=x1-x0,dz=z1-z0,len=dx*dx+dz*dz;
        double f=len==0?0:Math.clamp(((x-x0)*dx+(z-z0)*dz)/len,0,1);
        double ox=x-(x0+dx*f),oz=z-(z0+dz*f);
        return ox*ox+oz*oz;
    }
}
