package dev.realwalkers.worldgen;
import java.util.*;
/** Selects verge-only fixtures, never a block used as a road or doorway approach. */
final class RoadLighting {
    private RoadLighting(){}
    record Post(int x,int z,int rank){}
    static List<Post> posts(byte[] road,long salt){
        var options=new ArrayList<Post>();
        for(int z=2;z<=13;z++)for(int x=2;x<=13;x++){
            if(road[z*16+x]!=0)continue;
            int adjacent=0,rank=0;
            for(int q:new int[]{z*16+x-1,z*16+x+1,(z-1)*16+x,(z+1)*16+x}){
                if(road[q]>0)adjacent++;
                rank=Math.max(rank,road[q]);
            }
            if(adjacent==1&&(rank>=3||rank==2&&(salt&1)==0||rank==1&&(salt&7)==0))
                options.add(new Post(x,z,rank));
        }
        options.sort(Comparator.comparingInt(Post::rank).reversed().thenComparingLong(p->
            ClaimCityLayout.mix(salt+p.x*0x9e3779b97f4a7c15L+p.z*0x632be59bd9b4e019L)));
        var placed=new ArrayList<Post>(2);
        for(var p:options){
            if(!placed.isEmpty()&&(p.rank<3||placed.stream().anyMatch(q->Math.abs(q.x-p.x)+Math.abs(q.z-p.z)<10)))continue;
            placed.add(p);
            if(placed.size()>=2)break;
        }
        return List.copyOf(placed);
    }
}
