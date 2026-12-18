package dev.realwalkers.worldgen;

import dev.realwalkers.territory.TerritoryHundredPlan.Claim;
import java.util.*;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;

final class SpringLandscape {
    record Basin(int x,int z,int rx,int rz,Set<ChunkPos> lots,long seed){
        boolean owns(int a,int b){return lots.contains(new ChunkPos(a,b));}
        double shape(int wx,int wz){
            double u=(wx-x)/(double)rx,v=(wz-z)/(double)rz;
            double a=Math.atan2(v,u);
            return Math.hypot(u,v)-.10*Math.sin(a*3+seed%7)-.055*Math.cos(a*5+seed%11);
        }
    }
    final Basin pond,forest;
    private final int townward;
    private final boolean mature;
    SpringLandscape(Claim claim,long seed,BiPredicate<Integer,Integer> artery,boolean mature){
        this.mature=mature;
        pond=fit(claim,seed,artery,null,true);
        townward=pond==null||Math.abs(claim.centerZ()-pond.z)<4?1:Integer.signum(claim.centerZ()-pond.z);
        forest=fit(claim,seed^0x1b940L,artery,pond,false);
    }
    private static Basin fit(Claim claim,long seed,BiPredicate<Integer,Integer> artery,Basin prior,boolean water){
        int cx=claim.centerX()>>4,cz=claim.centerZ()>>4;
        for(int[] size:new int[][]{water?new int[]{3,3}:new int[]{4,3},new int[]{3,2},new int[]{2,2}}){
            Basin best=null;int score=Integer.MAX_VALUE;
            int rx=size[0]*16-8,rz=size[1]*16-8;
            for(int x=claim.minX()+2;x<=claim.maxX()-2;x++)for(int z=claim.minZ()+2;z<=claim.maxZ()-2;z++){
                if(Math.abs(x-cx)+Math.abs(z-cz)<7)continue;
                var lots=new LinkedHashSet<ChunkPos>();boolean ok=true;
                for(int dz=-size[1];dz<=size[1]&&ok;dz++)for(int dx=-size[0];dx<=size[0];dx++){
                    if(Math.hypot(Math.max(0,Math.abs(dx)*16-8)/(rx*1.21),
                                  Math.max(0,Math.abs(dz)*16-8)/(rz*1.21))>1)continue;
                    int a=x+dx,b=z+dz;
                    if(!claim.owns(a,b)||edge(claim,a,b)!=0||artery.test(a,b)||
                       Math.abs(a-cx)+Math.abs(b-cz)<5||prior!=null&&prior.owns(a,b)){
                        ok=false;break;
                    }
                    lots.add(new ChunkPos(a,b));
                }
                if(!ok)continue;
                int px=cx+(water?5:-6),pz=cz+(water?-4:5);
                int rank=12*(Math.abs(x-px)+Math.abs(z-pz))+(int)Math.floorMod(style(seed,x,z,0),10);
                if(rank<score){score=rank;best=new Basin(x*16+8,z*16+8,rx,rz,Set.copyOf(lots),seed);}
            }
            if(best!=null)return best;
        }
        return null;
    }
    boolean occupies(int x,int z){return pond!=null&&pond.owns(x,z)||forest!=null&&forest.owns(x,z);}
    int ground(int x,int z,int base){
        if(forest==null||!forest.owns(x>>4,z>>4))return base;
        double weight=Math.clamp((1.04-forest.shape(x,z))*2.2,0.0,1.0);
        double wave=2.7+1.7*Math.sin((x-forest.x)/13.0)+1.3*Math.cos((z-forest.z)/16.0);
        return base+(int)Math.round(weight*wave);
    }
    int landDirection(){return townward;}
    int shore(){
        if(pond==null)return 0;
        int shore=0;
        while(shore<pond.rz*2&&pond.shape(pond.x,pond.z+townward*shore)<1)shore++;
        return shore;
    }
    void plant(ChunkAccess c,int floor,ForestryYard.Site yard){
        var pos=c.getPos();
        if(pond!=null&&pond.lots.contains(pos)){
            for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                int wx=pos.getMinBlockX()+x,wz=pos.getMinBlockZ()+z;
                double r=pond.shape(wx,wz);
                int water=floor-1;
                if(r<1){
                    int depth=Math.min(6,1+(int)((1-r)*8));
                    int bottom=water-depth;
                    put(c,wx,bottom,wz,((wx+wz)&7)==0?Blocks.CLAY:Blocks.GRAVEL);
                    for(int y=bottom+1;y<=water;y++)put(c,wx,y,wz,Blocks.WATER);
                    put(c,wx,water+1,wz,Blocks.AIR);
                }else if(r<1.07){
                    put(c,wx,floor,wz,Math.floorMod(style(pond.seed,wx,wz,0),5)==0?Blocks.COARSE_DIRT:Blocks.GRASS_BLOCK);
                    if(Math.floorMod(style(pond.seed,wx,wz,1),9)==0)put(c,wx,floor+1,wz,Blocks.FERN);
                }
            }
            // One narrow timber landing on the town-facing shore, with unobstructed deep water ahead.
            int shore=shore();
            for(int a=-1;a<=1;a++)for(int b=shore-5;b<=shore+1;b++){
                int wx=pond.x+a,wz=pond.z+townward*b;
                if((wx>>4)!=pos.x||(wz>>4)!=pos.z)continue;
                put(c,wx,floor,wz,Blocks.SPRUCE_PLANKS);
                if((a==1||a==-1)&&b==shore-5)put(c,wx,floor+1,wz,Blocks.SPRUCE_FENCE);
            }
            return;
        }
        if(forest==null||!forest.lots.contains(pos))return;
        int x0=pos.getMinBlockX(),z0=pos.getMinBlockZ();
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++){
            if(forest.shape(x,z)>1.11)continue;
            long s=style(forest.seed,x,z,0);
            if((s&15)==0)put(c,x,ground(x,z,floor),z,Blocks.PODZOL);
            else if(Math.floorMod(s,27)==0)put(c,x,ground(x,z,floor)+1,z,Blocks.FERN);
        }
        // World-aligned candidates avoid a separate visibly rectangular tree patch in each chunk.
        for(int gz=Math.floorDiv(z0-4,7);gz<=Math.floorDiv(z0+19,7);gz++)
            for(int gx=Math.floorDiv(x0-4,7);gx<=Math.floorDiv(x0+19,7);gx++){
                long s=style(forest.seed,gx,gz,0);
                int x=gx*7+2+(int)Math.floorMod(s,4),z=gz*7+2+(int)Math.floorMod(s>>>10,4);
                if(forest.shape(x,z)>1.07||(s&7)==0||yard!=null&&yard.reserves(x,z))continue;
                int stem=ground(x,z,floor);int h=mature?(Math.floorMod(s>>>16,5)==0?8:12+(int)Math.floorMod(s>>>8,8)):5+(int)Math.floorMod(s>>>8,4), crown=stem+h;
                boolean birch=(s&3)==0;
                for(int a=x-3;a<=x+3;a++)for(int b=z-3;b<=z+3;b++){
                    if(a<x0||a>=x0+16||b<z0||b>=z0+16||!forest.owns(a>>4,b>>4)||yard!=null&&yard.reserves(a,b))continue;
                    int d=Math.abs(a-x)+Math.abs(b-z);
                    for(int y=crown-(mature?4:2);y<=crown+(mature?2:1);y++){
                        int rel=y-crown;
                        int limit=mature?(rel>=2?1:rel==1||rel==-4?3:5):y==crown+1?2:y==crown-2?3:4;
                        if(d<=limit&&c.getBlockState(new BlockPos(a,y,b)).isAir()){
                            var leaves=birch?Blocks.BIRCH_LEAVES:Blocks.OAK_LEAVES;
                            c.setBlockState(new BlockPos(a,y,b),leaves.defaultBlockState()
                                .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT,true),false);
                        }
                    }
                }
                if(x>=x0&&x<x0+16&&z>=z0&&z<z0+16)
                    for(int y=stem+1;y<=crown;y++)put(c,x,y,z,birch?Blocks.BIRCH_LOG:Blocks.OAK_LOG);
            }
    }
    private static void put(ChunkAccess c,int x,int y,int z,net.minecraft.world.level.block.Block b){
        c.setBlockState(new BlockPos(x,y,z),b.defaultBlockState(),false);
    }
}
