package dev.realwalkers.worldgen;

import java.util.*;
import dev.realwalkers.territory.TerritoryHundredPlan;
import dev.realwalkers.territory.ChunkTerritoryIndex;
import static dev.realwalkers.worldgen.CityFirstLayout.Use.*;

public final class ClaimCityLayoutCheck {
 public static void main(String[] args){
  int N=0;
  for(int rev:new int[]{3,4,8})for(int seed=0;seed<100;seed++)for(var c:TerritoryHundredPlan.make(seed*131L,-15,-15,k->false)){
   int i=(N++)%100, x0=c.centerX()>>4,z0=c.centerZ()>>4;
   var reachable=new HashSet<Long>();var queue=new ArrayDeque<int[]>();
   queue.add(new int[]{x0,z0});reachable.add(ChunkTerritoryIndex.key(x0,z0));
   while(!queue.isEmpty()){
    var p=queue.remove();
    for(var d:new int[][]{{-1,0},{1,0},{0,-1},{0,1}}){
     int x=p[0]+d[0], z=p[1]+d[1];
     if(ClaimCityLayout.street(c,x,z,seed,i,rev)&&reachable.add(ChunkTerritoryIndex.key(x,z)))queue.add(new int[]{x,z});
    }
   }
   int parcels=0,gates=0,homes=0;
   for(int z=c.minZ()-2;z<=c.maxZ()+2;z++)for(int x=c.minX()-2;x<=c.maxX()+2;x++){
    var p=ClaimCityLayout.parcel(c,x,z,seed,i,rev);
    need((p.use()!=OUTSIDE)==c.owns(x,z),"land use differs from ownership");
    if(p.use()==OUTSIDE)continue;parcels++;
    boolean accessible=reachable.contains(ChunkTerritoryIndex.key(x,z));
    if(ClaimCityLayout.gate(c,x,z)!=0){gates++;if(rev>=4)need(ClaimCityLayout.monumentalFace(c,x,z)!=0,"gatehouse absent");need(accessible,"gate unconnected");}
    if(ClaimCityLayout.edge(c,x,z)!=0)need(p.use()==WALL||ClaimCityLayout.gate(c,x,z)!=0,"missing boundary wall");
    if(p.use()==HOME)homes++;
    if(rev==8&&p.use()==STREET)need(accessible,"isolated local street");
    if(p.use()==HOME||p.use()==MARKET||p.use()==HALL)need(reachable.contains(ChunkTerritoryIndex.key(x+p.faceX(),z+p.faceZ())),"parcel has no route");
   }
   need(parcels==c.size()&&gates==4&&homes>40,"bad whole-claim layout");
   need(ClaimCityLayout.approach(c,c.minX()-2,z0)==ClaimCityLayout.WEST,"gap at outside approach");
  }
  System.out.println("CLAIM_CITY_LAYOUT_PASS cities="+N+" exactOwnedArea=true accessibleGates=4");
 }
 static void need(boolean b,String msg){if(!b)throw new AssertionError(msg);}
}
