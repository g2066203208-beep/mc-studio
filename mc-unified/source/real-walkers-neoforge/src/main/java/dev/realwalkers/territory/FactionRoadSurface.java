package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** Bounded, idempotent superflat demo construction. Never forces terrain or replaces structures. */
final class FactionRoadSurface {
    private record Strip(int x0,int z0,int x1,int z1) {}
    private final Map<Long,List<Strip>> byChunk=new HashMap<>();
    private final Set<Long> examined=new HashSet<>();
    private int laid;
    FactionRoadSurface(FactionRoadGraph graph){
        int w=FactionRoadGraph.HALF_WIDTH;
        for(var link:graph.links())for(int i=1;i<link.points().size();i++){
            var p=link.points().get(i-1);var q=link.points().get(i);
            int x0=Math.min(p.x(),q.x())-w,z0=Math.min(p.z(),q.z())-w;
            int x1=Math.max(p.x(),q.x())+w,z1=Math.max(p.z(),q.z())+w;
            for(int cx=x0>>4;cx<=x1>>4;cx++)for(int cz=z0>>4;cz<=z1>>4;cz++){
                int x=cx<<4,z=cz<<4;
                var cut=new Strip(Math.max(x,x0),Math.max(z,z0),Math.min(x+15,x1),Math.min(z+15,z1));
                byChunk.computeIfAbsent(ChunkPos.asLong(cx,cz),key->new ArrayList<>()).add(cut);
            }
        }
    }
    void tick(ServerLevel level){
        for(var player:level.players()){
            if(player.isSpectator())continue;
            var here=player.chunkPosition();
            for(int r=0;r<=4;r++)for(int dz=-r;dz<=r;dz++)for(int dx=-r;dx<=r;dx++){
                if(Math.max(Math.abs(dx),Math.abs(dz))!=r)continue;
                int x=here.x+dx,z=here.z+dz;long key=ChunkPos.asLong(x,z);
                if(examined.contains(key)||!byChunk.containsKey(key))continue;
                var chunk=level.getChunkSource().getChunkNow(x,z);
                if(chunk==null)continue;
                examined.add(key);
                // Two crossing links can share the same position; rasterize each column once.
                var desired=new BitSet(256);
                for(var s:byChunk.get(key))for(int k=s.x0;k<=s.x1;k++)for(int j=s.z0;j<=s.z1;j++)
                    desired.set((k&15)+16*(j&15));
                int placed=0;
                for(int b=desired.nextSetBit(0);b>=0;b=desired.nextSetBit(b+1)){
                    int bx=(x<<4)+(b&15),bz=(z<<4)+(b>>4);
                    int h=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,bx&15,bz&15);
                    var ground=new BlockPos(bx,h,bz);
                    // This demo's surveyed superflat terrain is grass at Y64. Never pave over farms/structures or under bridges.
                    if(h!=64||!level.getBlockState(ground).is(Blocks.GRASS_BLOCK)
                         ||!level.getBlockState(ground.above()).isAir()||!level.getBlockState(ground.above(2)).isAir()
                         ||!level.getBlockState(ground.above(3)).isAir())continue;
                    if(level.setBlock(ground,Blocks.DIRT_PATH.defaultBlockState(),3))placed++;
                }
                if(placed>0){
                    boolean first=laid==0;laid+=placed;
                    if(first)com.mojang.logging.LogUtils.getLogger().info("GODONE_INTERFACTION_FIRST_SURFACE chunk={},{} placed={}",x,z,placed);
                }
                return; // At most one already-loaded chunk per tick; no synchronous chunk loads.
            }
        }
    }
}
