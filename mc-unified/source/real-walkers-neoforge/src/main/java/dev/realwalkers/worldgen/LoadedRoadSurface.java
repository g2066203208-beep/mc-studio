package dev.realwalkers.worldgen;

import java.util.List;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/** Server-thread collector; its immutable result can be refined off-thread. Never tickets a chunk. */
final class LoadedRoadSurface {
    private static final int COLUMNS_PER_TICK=128;
    private record Column(int x,int z) {}
    private final List<NationLayoutPlanner.Cell> chunks;
    private final Map<Column,RoadFootpath.Surface> data=new HashMap<>();
    private int cursor;
    private final java.util.Set<NationLayoutPlanner.Cell> missing = new java.util.HashSet<>();
    LoadedRoadSurface(List<NationLayoutPlanner.Cell> corridor) {
        if(corridor.isEmpty()||corridor.size()>RoadFootpath.MAX_CORRIDOR_CHUNKS)
            throw new IllegalArgumentException("road corridor size");
        chunks=List.copyOf(new LinkedHashSet<>(corridor));
    }

    boolean step(ServerLevel level) {
        Objects.requireNonNull(level);
        if(!level.getServer().isSameThread())throw new IllegalStateException("sample on the server thread");
        int total=chunks.size()*256;
        int end=Math.min(cursor+COLUMNS_PER_TICK,total);
        while(cursor<end) {
            var cell=chunks.get(cursor/256);
            var chunk=level.getChunkSource().getChunkNow(cell.x(),cell.z());
            if(chunk==null||!chunk.hasPrimedHeightmap(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES)) {
                // Unknown columns are impassable. Do not request or generate missing data.
                missing.add(cell);
                cursor=Math.min(end,(cursor/256+1)*256);
                continue;
            }
            int local=cursor++%256;
            int x=cell.x()*16+(local&15),z=cell.z()*16+(local>>4);
            int feetY=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)+1;
            BlockPos feet=new BlockPos(x,feetY,z);
            if(feetY<=level.getMinBuildHeight()||feetY>=level.getMaxBuildHeight()-2
                ||!level.getWorldBorder().isWithinBounds(feet))continue;
            BlockPos floor=feet.below();
            boolean dry=chunk.getFluidState(floor).isEmpty();
            boolean sturdy=chunk.getBlockState(floor).isFaceSturdy(level,floor,Direction.UP);
            boolean headroom=free(level,feet)&&free(level,feet.above());
            if(dry&&sturdy&&headroom)
                data.put(new Column(x,z),new RoadFootpath.Surface(feetY,true,true,true,free(level,feet.above(2))));
        }
        return cursor==total;
    }

    int missingChunks() { return missing.size(); }

    RoadFootpath.Terrain snapshot() {
        if(cursor!=chunks.size()*256)throw new IllegalStateException("road survey is not finished");
        Map<Column,RoadFootpath.Surface> frozen=Map.copyOf(data);
        return (x,z)->Optional.ofNullable(frozen.get(new Column(x,z)));
    }

    /** Retain only complete, loaded chunk observations. Partial or missing rows cannot close a gap. */
    void appendCompleteTo(RoadSurfaceLedger ledger,long tick) {
        if(cursor!=chunks.size()*256)throw new IllegalStateException("road survey is not finished");
        Map<NationLayoutPlanner.Cell,Map<Integer,RoadFootpath.Surface>> byChunk=new HashMap<>();
        for(var cell:chunks)if(!missing.contains(cell))byChunk.put(cell,new HashMap<>());
        data.forEach((column,surface)->{
            var found=byChunk.get(new NationLayoutPlanner.Cell(column.x>>4,column.z>>4));
            if(found!=null)found.put(RoadSurfaceLedger.localIndex(column.x,column.z),surface);
        });
        byChunk.forEach((cell,columns)->ledger.record(cell,tick,columns));
    }

    private static boolean free(ServerLevel level,BlockPos pos) {
        var state=level.getBlockState(pos);
        return state.getFluidState().isEmpty()&&state.getCollisionShape(level,pos).isEmpty();
    }
}
