package dev.realwalkers.worldgen;

import java.util.*;
import dev.realwalkers.territory.TerritoryHundredPlan;
import net.minecraft.world.level.ChunkPos;
import static dev.realwalkers.worldgen.ClaimCityLayout.*;

public final class SpringFieldTracksCheck {
 public static void main(String[] args){
  for(long seed:new long[]{177361,1407,29811,6379,781337,99651}){
   var town=TerritoryHundredPlan.make(seed,-15,-15,k->false).getFirst();
   var roads=OldTownRoadPlan.forClaim(town,seed,0,true,true,true,true);
   var food=roads.food(seed,0,true);var lanes=roads.fieldTracks(seed,0);
   var root=food.fields().getFirst();
   if(lanes.port(root)!=food.fieldFront())throw new AssertionError("Granary must connect to original town road");
   var route=FoodDistrict.route(food,roads,seed,75,21);
   if(route==null||route.cropTargets().size()<12)throw new AssertionError("No potato patch after paving");
   int haul=0,small=0,walk=0,ports=0;
   for(var p:food.fields()){
    var map=lanes.surface(p,seed,p.equals(root),false);
    for(byte tag:map){if(tag==3)haul++;else if(tag==2)small++;else if(tag==1)walk++;}
    if(lanes.port(p)!=0)ports++;
    for(int face:new int[]{EAST,WEST,NORTH,SOUTH}){
     int rank=(lanes.trunk(p)&face)!=0?3:(lanes.branch(p)&face)!=0?2:0;
     if(rank==0)continue;
     var q=new ChunkPos(p.x+FoodDistrict.dx(face),p.z+FoodDistrict.dz(face));
     boolean ew=(face&3)!=0,negative=face==WEST||face==NORTH;
     int edge=negative?0:15;
     for(int i=(rank==3?6:7);i<=(rank==3?10:9);i++)if(map[(ew?i:edge)*16+(ew?edge:i)]<rank)
        throw new AssertionError("Broken lane mouth "+p+" "+face);
     if((lanes.port(p)&face)!=0){
        if(!roads.road(q.x,q.z))throw new AssertionError("Port has no street");
        var street=OrganicStreetSurface.paint(town,q.x,q.z,seed,0,0,false,21);
        for(int i=6;i<=10;i++)if(street[(ew?i:15-edge)*16+(ew?15-edge:i)]<2)
           throw new AssertionError("Wagon port narrowed across the road seam");
        var legacy=OrganicStreetSurface.paint(town,q.x,q.z,seed,0,0,false,20);
        if(java.util.Arrays.equals(legacy,street))throw new AssertionError("Port did not reach street on revision 21");
        continue;
     }
     if(!food.farm(q))throw new AssertionError("Farm track trespassed");
     int reverse=negative?face*2:face/2;
     if(((rank==3?lanes.trunk(q):lanes.branch(q))&reverse)==0)throw new AssertionError("Lanes do not cross chunk seam");
    }
   }
   if(haul<300||walk<100||ports<1||(haul+small+walk)>food.fields().size()*256*.23)
    throw new AssertionError("Roads overwhelm the fields or don't serve them "+seed);
   var quiet=roads.fieldTracks(seed,0,true);
   int paved=0,entries=0,wagonPlots=0;
   for(var lot:food.fields()){
     var mask=quiet.surface(lot,seed,lot.equals(root),false);
     int face=quiet.port(lot);
     if(face!=0){
       entries++;
       if(!roads.road(lot.x+FoodDistrict.dx(face),lot.z+FoodDistrict.dz(face)))throw new AssertionError("Isolated track");
     }
     if(quiet.trunk(lot)!=0)wagonPlots++;
     for(byte v:mask)if(v!=0)paved++;
   }
   if(wagonPlots!=1||entries<2||entries>4||paved*12>haul+small+walk)
      throw new AssertionError("Crop-first tracks must be small and tied to the street: "+seed+" "+entries+" "+paved);
   var newRoute=FoodDistrict.route(food,roads,seed,75,22);
   if(newRoute==null||newRoute.cropTargets().size()<12)throw new AssertionError("Crop-first removed the crop supply.");
   System.out.println("SPRING_CROP_FIRST seed="+seed+" previousTrackBlocks="+(haul+small+walk)+" newTrackBlocks="+paved+" entrances="+entries);
   System.out.println("FIELD_TRACK_PASS seed="+seed+" cart="+haul+" spur="+small+" foot="+walk+" ports="+ports+" wheatBelt="+food.fields().size());
   if(seed==177361){
    for(int z=town.minZ();z<=town.maxZ();z++){
     var b=new StringBuilder();
     for(int x=town.minX();x<=town.maxX();x++){
      var p=new ChunkPos(x,z);
      b.append(p.equals(root)?'G':lanes.port(p)!=0?'P':lanes.trunk(p)!=0?'#':lanes.branch(p)!=0?'+':food.farm(p)?'.':roads.road(x,z)?'|':food.ranch(p)?'r':' ');
     }
     System.out.println(z+" "+b);
    }
    System.out.println("West="+town.minX()+" root="+root+" next="+root.getMinBlockX()+" "+root.getMinBlockZ());
   }
  }
 }
}
