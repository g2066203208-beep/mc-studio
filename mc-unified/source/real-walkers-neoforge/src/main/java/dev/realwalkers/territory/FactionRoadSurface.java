package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

/** Bounded, idempotent superflat demo construction. Never forces terrain or replaces structures. */
final class FactionRoadSurface {
    private record Strip(int x0,int z0,int x1,int z1,int fromX,int fromZ,int dx,int dz,int station) {
        int lane(int x,int z){ return dx!=0?z-fromZ:x-fromX; }
        FactionRoadMaterials.Tile tile(int x,int z,long seed){
            return FactionRoadMaterials.naturalPlains(x,z,station+(x-fromX)*dx+(z-fromZ)*dz,lane(x,z),seed);
        }
    }
    private final Map<Long,List<Strip>> byChunk=new HashMap<>();
    private final Set<Long> examined=new HashSet<>();
    private int laid;
    FactionRoadSurface(FactionRoadGraph graph){
        int w=FactionRoadGraph.OUTER_HALF_WIDTH;
        for(var link:graph.links()){
          int station=0;
          for(int i=1;i<link.points().size();i++){
            var p=link.points().get(i-1);var q=link.points().get(i);
            int dx=Integer.signum(q.x()-p.x()),dz=Integer.signum(q.z()-p.z());
            int length=Math.abs(q.x()-p.x())+Math.abs(q.z()-p.z());
            int x0=Math.min(p.x(),q.x())-w,z0=Math.min(p.z(),q.z())-w;
            int x1=Math.max(p.x(),q.x())+w,z1=Math.max(p.z(),q.z())+w;
            for(int cx=x0>>4;cx<=x1>>4;cx++)for(int cz=z0>>4;cz<=z1>>4;cz++){
                int x=cx<<4,z=cz<<4;
                var cut=new Strip(Math.max(x,x0),Math.max(z,z0),Math.min(x+15,x1),Math.min(z+15,z1),p.x(),p.z(),dx,dz,station);
                byChunk.computeIfAbsent(ChunkPos.asLong(cx,cz),key->new ArrayList<>()).add(cut);
            }
            station+=length;
          }
        }
    }
    static net.minecraft.world.level.block.state.BlockState block(FactionRoadMaterials.Tile t,boolean eastWest){
        var b=switch(t){
            case PACKED_MUD->Blocks.PACKED_MUD;case COARSE_DIRT->Blocks.COARSE_DIRT;case ROOTED_DIRT->Blocks.ROOTED_DIRT;
            case SAND->Blocks.SAND;case SANDSTONE->Blocks.SANDSTONE;case SMOOTH_SANDSTONE->Blocks.SMOOTH_SANDSTONE;
            case OAK_PLANKS->Blocks.OAK_PLANKS;case SPRUCE_PLANKS->Blocks.SPRUCE_PLANKS;case STRIPPED_SPRUCE->Blocks.STRIPPED_SPRUCE_LOG;
            case GRAVEL->Blocks.GRAVEL;case RED_BRICKS->Blocks.BRICKS;case GRANITE->Blocks.GRANITE;
            case STONE_BRICKS->Blocks.STONE_BRICKS;case ANDESITE->Blocks.ANDESITE;case COBBLESTONE->Blocks.COBBLESTONE;
        };
        return t==FactionRoadMaterials.Tile.STRIPPED_SPRUCE
            ? b.defaultBlockState().setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,
                eastWest?net.minecraft.core.Direction.Axis.X:net.minecraft.core.Direction.Axis.Z)
            : b.defaultBlockState();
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
                var desired=new Strip[256];
                for(var s:byChunk.get(key))for(int k=s.x0;k<=s.x1;k++)for(int j=s.z0;j<=s.z1;j++)
                    {
                        int at=(k&15)+16*(j&15);
                        if(desired[at]==null||Math.abs(s.lane(k,j))<Math.abs(desired[at].lane(k,j)))desired[at]=s;
                    }
                int placed=0;
                for(int b=0;b<desired.length;b++){
                    var strip=desired[b];if(strip==null)continue;
                    int bx=(x<<4)+(b&15),bz=(z<<4)+(b>>4);
                    int h=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,bx&15,bz&15);
                    var ground=new BlockPos(bx,h,bz);
                    // This demo's surveyed superflat terrain is grass at Y64. Never pave over farms/structures or under bridges.
                    if(h!=64||!level.getBlockState(ground).is(Blocks.GRASS_BLOCK)
                         ||!level.getBlockState(ground.above()).isAir()||!level.getBlockState(ground.above(2)).isAir()
                         ||!level.getBlockState(ground.above(3)).isAir())continue;
                    var tile=strip.tile(bx,bz,level.getSeed());
                    if(tile==null)continue;
                    if(tile==FactionRoadMaterials.Tile.SAND &&
                       !level.getBlockState(ground.below()).isFaceSturdy(level,ground.below(),net.minecraft.core.Direction.UP))continue;
                    if(level.setBlock(ground,block(tile,strip.dx()!=0),3))placed++;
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
