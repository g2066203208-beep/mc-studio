package dev.realwalkers.territory;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/** Claimed boundary for ordinary hostile mobs. Movement traces never load chunks or scan actors. */
@EventBusSubscriber(modid="realwalkers")
public final class TerritoryMonsterBarrier {
    private TerritoryMonsterBarrier(){}
    private static final int CLEANUP_PERIOD=160;
    private static final int CLEANUP_RADIUS=2;
    private static final int CLEANUP_BUDGET=26;
    private static final int[][] ANCHORS={{8,8},{4,4},{11,4},{4,11},{11,11}};

    private static boolean applies(Entity entity){
        return entity instanceof Mob&&TerritoryNaturalSpawns.nativeHostile(entity.getType())
                &&!(entity instanceof TamableAnimal tame&&tame.isTame());
    }

    public static Vec3 clip(Entity entity,Vec3 movement){
        movement=CapitalWard.clip(entity,movement);
        if((movement.x==0&&movement.z==0)||!(entity.level() instanceof ServerLevel level)||!applies(entity))return movement;
        var mask=TerritoryNaturalSpawns.protectedChunks(level);if(mask.isEmpty())return movement;
        double fraction=TerritoryBoundaryTrace.allowedFraction(mask::contains,entity.getX(),entity.getZ(),movement.x,movement.z);
        return fraction<1?new Vec3(movement.x*fraction,movement.y,movement.z*fraction):movement;
    }

    @SubscribeEvent(priority=EventPriority.LOWEST) public static void teleport(EntityTeleportEvent e){
        var entity=e.getEntity();
        if(!(entity.level() instanceof ServerLevel level)||!applies(entity))return;
        var mask=TerritoryNaturalSpawns.protectedChunks(level);
        if(!mask.isEmpty()&&!TerritoryBoundaryTrace.isClaimed(mask::contains,entity.getX(),entity.getZ())
            &&TerritoryBoundaryTrace.isClaimed(mask::contains,e.getTargetX(),e.getTargetZ()))e.setCanceled(true);
    }

    @SubscribeEvent public static void previouslyInside(EntityTickEvent.Post e){
        if(!(e.getEntity() instanceof Mob mob)||!(mob.level() instanceof ServerLevel level)||
            (level.getGameTime()+mob.getId())%CLEANUP_PERIOD!=0||!applies(mob))return;
        if(!mob.isAlive()||mob.hasCustomName()||mob.isPersistenceRequired()||mob.isNoAi()||
            mob.isLeashed()||mob.isPassenger()||mob.isVehicle()||mob.getTarget()!=null||
            !TerritoryNaturalSpawns.official(level)||!TerritoryNaturalSpawns.protects(level,mob.blockPosition()))return;
        // Don't visibly shuffle hostiles during an encounter; skip anything a nearby player could be following.
        if(level.getNearestPlayer(mob,28)!=null)return;
        // Only ordinary, nonpersistent mobs near a loaded edge are eligible. No deletion/fallback.
        var mask=TerritoryNaturalSpawns.protectedChunks(level);
        var out=outside(level,mob,mask);
        if(out!=null){mob.getNavigation().stop();mob.teleportTo(out.getX()+.5,out.getY(),out.getZ()+.5);mob.setDeltaMovement(Vec3.ZERO);}
    }

    private static BlockPos outside(ServerLevel level,Mob mob,Set<Long> mask){
        var c=mob.chunkPosition();int checked=0;
        for(int r=1;r<=CLEANUP_RADIUS;r++)for(int dx=-r;dx<=r;dx++)for(int dz=-r;dz<=r;dz++){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
            int cx=c.x+dx,cz=c.z+dz;
            if(mask.contains(ChunkTerritoryIndex.key(cx,cz))||level.getChunkSource().getChunkNow(cx,cz)==null)continue;
            for(var a:ANCHORS){
                if(checked++>=CLEANUP_BUDGET)return null;
                int x=(cx<<4)+a[0],z=(cz<<4)+a[1];
                int y=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
                var p=new BlockPos(x,y,z);
                if(safe(level,mob,p))return p;
            }
        }
        return null;
    }

    private static boolean safe(ServerLevel level,Mob mob,BlockPos p){
        if(!level.getWorldBorder().isWithinBounds(p)||level.isOutsideBuildHeight(p.above((int)Math.ceil(mob.getBbHeight())))||
           level.getNearestPlayer(p.getX()+.5,p.getY(),p.getZ()+.5,24,false)!=null)return false;
        var floor=p.below();var block=level.getBlockState(floor);
        if(!block.isFaceSturdy(level,floor,Direction.UP)||!level.getFluidState(floor).isEmpty()||
            block.is(Blocks.CACTUS)||block.is(Blocks.MAGMA_BLOCK)||block.is(Blocks.CAMPFIRE)||block.is(Blocks.SOUL_CAMPFIRE)||
            block.is(Blocks.POWDER_SNOW)||block.is(Blocks.SWEET_BERRY_BUSH)||block.is(Blocks.WITHER_ROSE))return false;
        int clearance=Math.max(2,(int)Math.ceil(mob.getBbHeight()));
        for(int i=0;i<clearance;i++){
            var q=p.above(i);
            if(!level.getBlockState(q).isAir()||!level.getFluidState(q).isEmpty())return false;
        }
        var shifted=mob.getBoundingBox().move(p.getX()+.5-mob.getX(),p.getY()-mob.getY(),p.getZ()+.5-mob.getZ());
        // Movement collision must not force generation of a neighboring chunk for a large mob.
        if(shifted.minX<(p.getX()>>4)*16||shifted.maxX>((p.getX()>>4)+1)*16||
           shifted.minZ<(p.getZ()>>4)*16||shifted.maxZ>((p.getZ()>>4)+1)*16)return false;
        return level.noCollision(mob,shifted)&&level.getEntities(mob,shifted,Entity::isAlive).isEmpty();
    }
}
