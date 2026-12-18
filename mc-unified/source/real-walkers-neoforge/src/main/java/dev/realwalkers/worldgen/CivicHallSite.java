package dev.realwalkers.worldgen;

import java.util.function.BiPredicate;
import dev.realwalkers.territory.TerritoryHundredPlan.Claim;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;

/** Facing is the public side. The access port is the center of the neighboring road chunk. */
record CivicHallSite(int x,int z,int size,int facing,int port) {
    int width(){return size*16;}
    boolean owns(int cx,int cz){return cx>=x&&cx<x+size&&cz>=z&&cz<z+size;}
    boolean portChunk(int cx,int cz){
        return switch(facing){
            case NORTH->cz==z&&cx==x+port;case SOUTH->cz==z+size-1&&cx==x+port;
            case WEST->cx==x&&cz==z+port;default->cx==x+size-1&&cz==z+port;
        };
    }
    int dx(){return facing==WEST?-1:facing==EAST?1:0;}
    int dz(){return facing==NORTH?-1:facing==SOUTH?1:0;}
    int u(int wx,int wz){return (facing&12)!=0?wx-x*16:wz-z*16;}
    int v(int wx,int wz){
        return switch(facing){case NORTH->wz-z*16;case SOUTH->(z+size)*16-1-wz;
            case WEST->wx-x*16;default->(x+size)*16-1-wx;};
    }
    int worldX(int u,int v){return (facing&12)!=0?x*16+u:facing==WEST?x*16+v:(x+size)*16-1-v;}
    int worldZ(int u,int v){return (facing&3)!=0?z*16+u:facing==NORTH?z*16+v:(z+size)*16-1-v;}
    static CivicHallSite find(Claim c,BiPredicate<Integer,Integer> reserved,
                                BiPredicate<Integer,Integer> road,long salt){
        return find(c,reserved,road,salt,c.size()>=400?4:3);
    }
    static CivicHallSite find(Claim c,BiPredicate<Integer,Integer> reserved,
                              BiPredicate<Integer,Integer> road,long salt,int largest){
        int cx=c.centerX()>>4,cz=c.centerZ()>>4;
        for(int size=largest;size>=2;size--){
            CivicHallSite best=null;long bestScore=Long.MAX_VALUE;
            for(int z=c.minZ()+1;z+size-1<c.maxZ();z++)for(int x=c.minX()+1;x+size-1<c.maxX();x++){
                boolean good=true;
                int removed=0;
                for(int dz=0;dz<size&&good;dz++)for(int dx=0;dx<size;dx++){
                    int i=x+dx,j=z+dz;
                    if(!c.owns(i,j)||edge(c,i,j)!=0||reserved.test(i,j)||(i==cx-1&&j==cz+1)){good=false;break;}
                    if(road.test(i,j))removed++;
                }
                if(!good)continue;
                for(int side:new int[]{NORTH,SOUTH,WEST,EAST})for(int lane=0;lane<size;lane++){
                    int px=side==WEST?x-1:side==EAST?x+size:x+lane;
                    int pz=side==NORTH?z-1:side==SOUTH?z+size:z+lane;
                    if(!reserved.test(px,pz)||!road.test(px,pz))continue;
                    int inward=side==NORTH?z-cz:side==SOUTH?cz-(z+size-1):side==WEST?x-cx:cx-(x+size-1);
                    if(inward<0)continue;
                    long dist=Math.abs(px-cx)+Math.abs(pz-cz);
                    long score=dist*200L+removed*28L+Math.abs(2*lane+1-size)*14L+
                        Math.floorMod(style(salt,x,z,side),17L);
                    if(score<bestScore){bestScore=score;best=new CivicHallSite(x,z,size,side,lane);}
                }
            }
            if(best!=null)return best;
        }
        return null;
    }
}
