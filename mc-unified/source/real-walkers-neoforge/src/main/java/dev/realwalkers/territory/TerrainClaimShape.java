package dev.realwalkers.territory;

import java.util.*;
import java.util.function.*;
import net.minecraft.world.level.ChunkPos;

/** Seeded edge selection, with a connected core, no interior holes, and no diagonal corner islands. */
public final class TerrainClaimShape {
    private TerrainClaimShape(){}
    public static Set<Long> fit(TerritoryHundredPlan.Claim area,long seed,Set<Long> protectedCells,LongPredicate available,ToIntFunction<ChunkPos> badGround){
        var occupied=new LinkedHashSet<Long>();var rank=new HashMap<Long,Long>();
        for(int z=area.minZ()-1;z<=area.maxZ()+1;z++)for(int x=area.minX()-1;x<=area.maxX()+1;x++){
            long k=ChunkPos.asLong(x,z);
            boolean core=x>=area.minX()&&x<=area.maxX()&&z>=area.minZ()&&z<=area.maxZ();
            if(core||available.test(k))occupied.add(k);
        }
        // Only sample a narrow band that may actually become an edge. No chunk generation.
        int centerX=area.centerX()>>4,centerZ=area.centerZ()>>4;
        int target=500+Math.floorMod(hash(seed+area.banner()*37L),38);
        target=Math.max(target,protectedCells.size()+80);
        for(long k:occupied){
            int x=ChunkPos.getX(k),z=ChunkPos.getZ(k);
            if(Math.abs(x-centerX)<=7&&Math.abs(z-centerZ)<=7||protectedCells.contains(k))continue;
            long tie=Math.floorMod(hash(seed^k^(long)area.banner()*0x9E3779B97F4A7C15L),256);
            rank.put(k,4096L*badGround.applyAsInt(new ChunkPos(x,z))+
                24L*(Math.abs(x-centerX)+Math.abs(z-centerZ))*16+tie);
        }
        var candidates=rank.keySet().stream().sorted(Comparator.<Long>comparingLong(rank::get).reversed().thenComparingLong(Long::longValue)).toList();
        for(boolean changed=true;occupied.size()>target&&changed;){
            changed=false;
            for(long k:candidates){
                if(!occupied.contains(k)||!isEdge(k,occupied))continue;
                occupied.remove(k);
                if(!connected(occupied)){occupied.add(k);continue;}
                changed=true;if(occupied.size()<=target)break;
            }
        }
        return occupied.size()>=500&&occupied.size()<=600?Set.copyOf(occupied):Set.of();
    }
    private static boolean isEdge(long k,Set<Long> set){
        final int x=ChunkPos.getX(k),z=ChunkPos.getZ(k);
        return !set.contains(ChunkPos.asLong(x+1,z))||!set.contains(ChunkPos.asLong(x-1,z))
            ||!set.contains(ChunkPos.asLong(x,z+1))||!set.contains(ChunkPos.asLong(x,z-1));
    }
    public static boolean connected(Set<Long> set){
        if(set.isEmpty())return false;
        var seen=new HashSet<Long>();var open=new ArrayDeque<Long>();long first=set.iterator().next();
        seen.add(first);open.add(first);
        while(!open.isEmpty()){
            long k=open.remove();int x=ChunkPos.getX(k),z=ChunkPos.getZ(k);
            for(long q:new long[]{ChunkPos.asLong(x+1,z),ChunkPos.asLong(x-1,z),ChunkPos.asLong(x,z+1),ChunkPos.asLong(x,z-1)})
                if(set.contains(q)&&seen.add(q))open.add(q);
        }
        return seen.size()==set.size();
    }
    private static long hash(long x){
        x=(x^(x>>>30))*0xbf58476d1ce4e5b9L;x=(x^(x>>>27))*0x94d049bb133111ebL;return x^(x>>>31);
    }
}
