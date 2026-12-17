package dev.realwalkers.territory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;
import java.util.function.LongPredicate;

/** Exact native chunk footprints: seeded, closed, connected, separated, and hole-free. */
public final class TerritoryHundredPlan {
    public static final int COUNT=100, STRIDE=32;
    public record Claim(String id,int minX,int minZ,int width,int depth,int banner,int rgb,java.util.Set<Long> footprint){
        public Claim(String id,int minX,int minZ,int width,int depth,int banner,int rgb){
            this(id,minX,minZ,width,depth,banner,rgb,java.util.Set.of());
        }
        public Claim {footprint=java.util.Set.copyOf(footprint);}
        public boolean owns(int x,int z){
            return footprint.isEmpty()?x>=minX&&x<=maxX()&&z>=minZ&&z<=maxZ():
                footprint.contains(net.minecraft.world.level.ChunkPos.asLong(x,z));
        }
        public int maxX(){return minX+width-1;}
        public int maxZ(){return minZ+depth-1;}
        public int centerX(){return (minX+width/2)*16+8;}
        public int centerZ(){return (minZ+depth/2)*16+8;}
        public int size(){return footprint.isEmpty()?width*depth:footprint.size();}
    }
    private TerritoryHundredPlan(){}
    public static List<Claim> make(long seed,int regionChunkX,int regionChunkZ,LongPredicate occupied){
        var rng=new SplittableRandom(seed^0xa83feac731d2e9d9L);
        var claims=new ArrayList<Claim>(COUNT);
        for(int cell=0;cell<1000 && claims.size()<COUNT;cell++){
            int col=cell%10,row=cell/10;
            long originX=(long)regionChunkX+col*STRIDE,originZ=(long)regionChunkZ+row*STRIDE;
            if(originX < -1874968 || originZ < -1874968 || originX>1874968 || originZ>1874968)continue;
            int w=22+rng.nextInt(4),lo=(500+w-1)/w,hi=600/w,d=rng.nextInt(lo,hi+1);
            int x=(int)originX+rng.nextInt(2,STRIDE-w-1),z=(int)originZ+rng.nextInt(2,STRIDE-d-1);
            if(overlaps(x,z,w,d,occupied))continue;
            int n=claims.size()+1;
            claims.add(new Claim(String.format(Locale.ROOT,"realm_%03d",n),x,z,w,d,n,color(n)));
        }
        if(claims.size()!=COUNT)throw new IllegalStateException("not enough room for 100 nonoverlapping territories");
        return List.copyOf(claims);
    }
    private static boolean overlaps(int x,int z,int w,int d,LongPredicate foreign){
        for(int j=z-1;j<=z+d;j++)for(int i=x-1;i<=x+w;i++)if(foreign.test(ChunkTerritoryIndex.key(i,j)))return true;
        return false;
    }
    public static int color(int n){
        int[] p={0x568AAD,0xB27243,0x7F984F,0x9880AC,0x48A09B,0xC09947,0xB45B72,0x5B76B4,0x7C9D8D,0xA28C65};
        return p[(n*7+n/10)%p.length];
    }
}

