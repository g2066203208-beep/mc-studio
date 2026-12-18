package dev.realwalkers;

import dev.realwalkers.worldgen.CityFirstGenerator;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Enrolled visitors use a real street approach and a guest bed, never the household roster. */
@EventBusSubscriber(modid="realwalkers")
public final class SpringVisitors extends SavedData {
    private static final String TOWN="realm_001", KEY="GodoneSpringVisitor";
    private static final Factory<SpringVisitors> FACTORY=new Factory<>(SpringVisitors::new,
        (nbt,provider)->{var d=new SpringVisitors();if(nbt.contains("Day"))d.lastArrival=nbt.getLong("Day");return d;},null);
    private long lastArrival=Long.MIN_VALUE;
    @Override public CompoundTag save(CompoundTag n,net.minecraft.core.HolderLookup.Provider p){
        n.putLong("Day",lastArrival);return n;
    }
    public static boolean ownsMotion(Walker w){return w.getPersistentData().contains(KEY,CompoundTag.TAG_COMPOUND);}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var server=e.getServer();int tick=server.getTickCount();
        if(tick%10!=0)return;
        var l=server.overworld();
        if(!(l.getChunkSource().getGenerator() instanceof CityFirstGenerator))return;
        var inn=InnService.site(l,TOWN);
        if(inn==null||!CityPatrols.loaded(l,inn.door()))return;
        var audience=l.players().stream().filter(p->p.isAlive()&&!p.isSpectator()&&inn.door().closerToCenterThan(p.position(),64)).toList();
        if(audience.isEmpty())return;
        var actors=l.getEntitiesOfClass(Walker.class,new net.minecraft.world.phys.AABB(inn.door()).inflate(64),SpringVisitors::ownsMotion);
        for(var w:actors)advance(l,w,inn);
        int hour=(int)Math.floorMod(l.getDayTime(),24000L);
        if(tick%80!=0||hour<11600||hour>=13300||!actors.isEmpty())return;
        long day=Math.floorDiv(l.getDayTime(),24000L);
        var db=l.getDataStorage().computeIfAbsent(FACTORY,"godone_spring_visitors");
        if(db.lastArrival==day)return;
        var door=l.getBlockState(inn.door());
        if(!(door.getBlock() instanceof DoorBlock))return;
        var outward=door.getValue(DoorBlock.FACING);
        var goal=inn.door().relative(outward,2);
        int probes=0;
        for(var raw:BlockPos.withinManhattan(goal,22,0,22)){
            var p=raw.immutable();int dist=p.distManhattan(goal);
            if(dist<15||dist>22||!CityPatrols.walkable(l,p)||!l.canSeeSky(p)||
                !TOWN.equals(WantedWarrants.location(l,p))||audience.stream().anyMatch(observer->p.closerToCenterThan(observer.position(),9)))continue;
            var floor=l.getBlockState(p.below());
            if(!(floor.is(Blocks.STONE)||floor.is(Blocks.COBBLESTONE)||floor.is(Blocks.ANDESITE)||floor.is(Blocks.STONE_BRICKS)))continue;
            if(++probes>8)return;
            var w=Walkers.TYPE.get().create(l);if(w==null)return;
            w.setUUID(UUID.nameUUIDFromBytes(("godone/spring-visitor/"+l.getSeed()+"/"+day).getBytes(StandardCharsets.UTF_8)));
            w.setCustomName(Component.literal("过路旅客"));
            w.setPersistenceRequired();
            w.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,0,0);
            // Preflight starts on the verified sturdy walking surface before the first entity tick.
            w.setOnGround(true);
            var data=new CompoundTag();
            data.putLong("Arrival",p.asLong());data.putLong("Day",day);data.putString("Phase","APPROACH");
            w.getPersistentData().put(KEY,data);
            if(!l.noCollision(w,w.getBoundingBox())||!InnVisits.walk(l,TOWN,w,goal))continue;
            if(!l.addFreshEntity(w))continue;
            db.lastArrival=day;db.setDirty();
            System.out.println("GODONE_SPRING_VISITOR_ARRIVAL visitor="+w.getUUID()+" street="+p);
            return;
        }
    }

    private static void advance(ServerLevel l,Walker w,CityFirstGenerator.InnSite inn){
        if(!w.isAlive()||w.isLawfullyRestrained()||w.isPassenger()||w.getTarget()!=null)return;
        var data=w.getPersistentData().getCompound(KEY);var phase=data.getString("Phase");
        var door=l.getBlockState(inn.door());if(!(door.getBlock() instanceof DoorBlock))return;
        var front=inn.door().relative(door.getValue(DoorBlock.FACING),2);
        long day=Math.floorDiv(l.getDayTime(),24000L);
        if(phase.equals("APPROACH")){
            if(day>data.getLong("Day"))data.putString("Phase","RETURN");
            else if(!w.reached(front)){InnVisits.walk(l,TOWN,w,front);return;}
            else{
                data.putString("Phase","INN");
                w.getNavigation().stop();
                System.out.println("GODONE_SPRING_VISITOR_AT_INN visitor="+w.getUUID()+" door="+inn.door());
            }
        }
        if(data.getString("Phase").equals("INN")){
            if(InnVisits.roadOvernight(l,w))return;
            if(day<=data.getLong("Day"))return;
            data.putString("Phase","RETURN");
        }
        if(data.getString("Phase").equals("RETURN")){
            var street=BlockPos.of(data.getLong("Arrival"));
            if(!w.reached(street)){InnVisits.walk(l,TOWN,w,street);return;}
            data.putString("Phase","DEPARTED");
            w.getNavigation().stop();
            System.out.println("GODONE_SPRING_VISITOR_LEFT visitor="+w.getUUID()+" street="+street);
        }
        // Retire only out of view. A visitor is never teleported home or removed in front of the player.
        if(data.getString("Phase").equals("DEPARTED")&&l.players().stream().noneMatch(p->w.distanceToSqr(p)<48*48))w.discard();
    }
}
