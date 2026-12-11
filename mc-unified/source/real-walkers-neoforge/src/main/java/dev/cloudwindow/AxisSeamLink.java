package dev.cloudwindow;

import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * World-agnostic alignment and server preflight for a vertical seam.
 * Render/collision handoff and existing vehicle/passenger adapters remain separate.
 * Does not resolve unknown endpoints, generate chunks, teleport or enroll entities on its own.
 */
public record AxisSeamLink(ResourceKey<Level> a,ResourceKey<Level> b,AxisSeamGrid grid) {
    public AxisSeamLink {
        Objects.requireNonNull(a); Objects.requireNonNull(b); Objects.requireNonNull(grid);
        if(a.equals(b))throw new IllegalArgumentException("Distinct dimensions required");
    }
    public record Target(ServerLevel level,Vec3 position){}
    public enum Check { READY, WRONG_SIDE, WORLD_MISSING, CHUNK_NOT_READY, OBSTRUCTED, ENTITY_UNSUPPORTED }
    public record Request(Check check,Target target){}

    public Request prepare(MinecraftServer server,Entity entity){
        return prepare(server,entity,Vec3.ZERO);
    }

    Request prepare(MinecraftServer server,Entity entity,Vec3 faceOffset){
        if(entity.isRemoved()||!entity.isAlive()||entity.isPassenger()||entity.isVehicle())
            return new Request(Check.ENTITY_UNSUPPORTED,null);
        var current=entity.level().dimension();
        if(!a.equals(current)&&!b.equals(current))return new Request(Check.WRONG_SIDE,null);
        boolean forward=a.equals(current);
        var level=server.getLevel(forward?b:a);
        if(level==null)return new Request(Check.WORLD_MISSING,null);
        var pos=entity.position();
        var out=grid.map(forward,new AxisSeamGrid.Point(pos.x,pos.y,pos.z));
        var next=new Vec3(out.x(),out.y(),out.z()).add(faceOffset);
        var box=entity.getBoundingBox().move(next.subtract(pos));
        int minX=BlockPos.containing(box.minX,0,0).getX()>>4, maxX=BlockPos.containing(Math.nextDown(box.maxX),0,0).getX()>>4;
        int minZ=BlockPos.containing(0,0,box.minZ).getZ()>>4, maxZ=BlockPos.containing(0,0,Math.nextDown(box.maxZ)).getZ()>>4;
        for(int x=minX;x<=maxX;x++)for(int z=minZ;z<=maxZ;z++)
            if(level.getChunkSource().getChunkNow(x,z)==null)return new Request(Check.CHUNK_NOT_READY,null);
        if(box.minY<level.getMinBuildHeight()||box.maxY>=level.getMaxBuildHeight()||
           !level.getWorldBorder().isWithinBounds(box) || !level.noCollision(entity,box))
            return new Request(Check.OBSTRUCTED,null);
        return new Request(Check.READY,new Target(level,next));
    }
}
