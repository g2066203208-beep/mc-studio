package dev.realwalkers.territory;
import java.util.*;
public final class FactionRoadNaturalCheck {
 public static void main(String[] args){
  int paving=0,verge=0,adj=0,same=0;
  var styles=EnumSet.noneOf(FactionRoadMaterials.Tile.class);
  for(int t=-112;t<112;t++)for(int lane=-7;lane<=7;lane++){
   var a=FactionRoadMaterials.naturalPlains(t,641+lane,t,lane,109);
   if(a!=FactionRoadMaterials.naturalPlains(t,641+lane,t,lane,109))throw new AssertionError("unstable");
   if(Math.abs(lane)<=5){
    if(a==null)throw new AssertionError("hole in 11-block carriageway");
    paving++;styles.add(a);
    if(t> -112){adj++;if(a==FactionRoadMaterials.naturalPlains(t-1,641+lane,t-1,lane,109))same++;}
   }else if(a!=null)verge++;
  }
  if(styles.size()!=3||verge<60||verge>=800||same*100L/adj<76)throw new AssertionError("patch/verge");
  if(FactionRoadGraph.HALF_WIDTH*2+1!=11||FactionRoadGraph.SHOULDER_WIDTH!=2)throw new AssertionError("cross section");
  System.out.printf("PASS: %d uninterrupted 11-wide road positions; %d natural verge patches; %d%% longitudinal match%n",paving,verge,same*100/adj);
 }
}
