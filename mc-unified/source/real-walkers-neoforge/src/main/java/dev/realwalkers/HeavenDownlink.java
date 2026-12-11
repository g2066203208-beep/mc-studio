package dev.realwalkers;

import angelgate.Gate;
import dev.cloudwindow.HeavenReturnScene;
import dev.cloudwindow.CeHeavenBridge;
import dev.cloudwindow.HeavenAperturePriority;
import dev.cloudwindow.SableAttachmentGuard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** The entire area below the Heaven floor is a return boundary; never places a portal or block. */
@EventBusSubscriber(modid="realwalkers")
public final class HeavenDownlink {
    private static final double RETURN_Y=Gate.HEAVEN_FLOOR-1d;
    private static final double WARM_DISTANCE=12d;
    private static final double SCENE_DISTANCE=27d;
    private static final TicketType<ChunkPos> NEARBY=TicketType.create(
        "realwalkers_heaven_return",java.util.Comparator.comparingLong(ChunkPos::toLong),36);
    private HeavenDownlink(){}

    @SubscribeEvent public static void entity(EntityTickEvent.Post event){
        var e=event.getEntity();
        if(e instanceof Player||e.isPassenger()||e.isRemoved()||e.getY()>=RETURN_Y
            ||!(e.level() instanceof ServerLevel source)||!source.dimension().equals(Gate.HEAVEN))return;
        ServerLevel target=source.getServer().getLevel(Level.OVERWORLD);
        if(target==null||!e.canChangeDimensions(source,target))return;
        if(CeHeavenBridge.ownsHeavenSeam(e)||!SableAttachmentGuard.allowCrossing(e,"broad-return-entity"))return;
        var dest=new Vec3(e.getX(),target.getMaxBuildHeight()+2d,e.getZ());
        var motion=e.getDeltaMovement();
        var moved=e.changeDimension(new DimensionTransition(target,dest,motion,e.getYRot(),e.getXRot(),
            DimensionTransition.PLACE_PORTAL_TICKET.then(arrived->arrived.fallDistance=0)));
        if(moved!=null&&Boolean.getBoolean("realwalkers.heaven.traceReturn"))
            com.mojang.logging.LogUtils.getLogger().info("HEAVEN_DOWNLINK entity={} returned to {} with velocity {}",
                e.getType().toShortString(),dest,motion);
    }

    @SubscribeEvent public static void player(PlayerTickEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer p)||!p.isAlive()||p.isPassenger()
            ||!p.serverLevel().dimension().equals(Gate.HEAVEN))return;
        if(CeHeavenBridge.ownsHeavenSeam(p)){
            HeavenReturnScene.forget(p);
            return;
        }
        double y=p.getY();
        if(y>RETURN_Y+SCENE_DISTANCE){HeavenReturnScene.forget(p);return;}
        var target=p.server.getLevel(Level.OVERWORLD);
        if(target==null)return;
        var motion=p.getDeltaMovement();
        if(y>=RETURN_Y){
            HeavenReturnScene.warm(p,target);
            if(y<=RETURN_Y+WARM_DISTANCE&&motion.y<0&&Math.floorMod(p.tickCount+p.getId(),8)==0){
                var chunk=p.chunkPosition();
                target.getChunkSource().addRegionTicket(NEARBY,chunk,2,chunk);
            }
            return;
        }
        if(!SableAttachmentGuard.allowCrossing(p,"broad-return-player"))return;
        // An actual open aperture owns its eye-plane crossing before the broad floor fallback.
        if(HeavenAperturePriority.preferPhysical(p)){HeavenAperturePriority.deferred();return;}
        // Give nearby falling items a few ticks to follow the last player out.
        var leavingChunk=p.chunkPosition();
        p.serverLevel().getChunkSource().addRegionTicket(NEARBY,leavingChunk,2,leavingChunk);
        double x=p.getX(),z=p.getZ(),arrival=target.getMaxBuildHeight()+2d;
        p.teleportTo(target,x,arrival,z,p.getYRot(),p.getXRot());
        HeavenReturnScene.forget(p);
        p.setDeltaMovement(motion);
        p.hurtMarked=true;
        p.fallDistance=0;
        com.mojang.logging.LogUtils.getLogger().info(
            "HEAVEN_DOWNLINK returned {} from y={} to ({},{},{}) preserving velocity {}",
            p.getGameProfile().getName(),y,x,arrival,z,motion);
    }
}
