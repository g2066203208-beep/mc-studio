package dev.realwalkers.territory;
import java.util.*;
public final class FactionRoadMaterialsCheck {
 public static void main(String[] args) {
  var t=EnumSet.noneOf(FactionRoadMaterials.Tile.class);
  for(int u=96;u<176;u++)for(int lane=-3;lane<=3;lane++)t.add(FactionRoadMaterials.surface(u,lane,true,40,500));
  if(t.size()<11)throw new AssertionError("one or more native tile variants absent: "+t);
  for(int seam:new int[]{116,136,156}){
   Set<FactionRoadMaterials.Tile> row=new HashSet<>();
   for(int lane=-3;lane<=3;lane++)row.add(FactionRoadMaterials.surface(seam,lane,true,40,500));
   if(row.size()<2)throw new AssertionError("abrupt seam "+seam);
  }
  for(int profile=0;profile<8;profile++)for(int lane=-3;lane<=3;lane++){
   var start=FactionRoadMaterials.surface(0,lane,false,profile,500);
   if(!Set.of(FactionRoadMaterials.Tile.PACKED_MUD,FactionRoadMaterials.Tile.ROOTED_DIRT,FactionRoadMaterials.Tile.COARSE_DIRT).contains(start))throw new AssertionError("road mouth is not earth");
  }
  System.out.println("PASS: four palettes, "+t.size()+" native block variants, three staggered seams");
 }
}
