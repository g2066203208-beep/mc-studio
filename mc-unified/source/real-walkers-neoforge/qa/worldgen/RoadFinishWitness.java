package dev.realwalkers.worldgen;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
public final class RoadFinishWitness {
 public static void run(ServerLevel level) {
  long seed=level.getSeed();
  var c=CityFirstGenerator.claims(seed).getFirst();
  int masks=0, cells=0, apron=0, usable=0;
  for(int z=c.minZ();z<=c.maxZ();z++)for(int x=c.minX();x<=c.maxX();x++) {
   if(!ClaimCityLayout.street(c,x,z,seed,0,40))continue;
   int gate=ClaimCityLayout.gate(c,x,z);
   var a=OrganicStreetSurface.paint(c,x,z,seed,0,gate,false,39);
   var b=OrganicStreetSurface.paint(c,x,z,seed,0,gate,false,40);
   if(!Arrays.equals(a,b))throw new IllegalStateException("Street routing changed at "+x+","+z);
   masks++;for(byte cell:b)if(cell>0)cells++;
  }
  int wall=c.minZ()*16,cx=((c.centerX()>>4)<<4)+7;
  for(int run=6;run<=31;run++)for(int dx=-5;dx<=5;dx++){
   var col=new BlockPos(cx+dx,75,wall-run);level.getChunk(col);
   var pos=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,col).below();
   if(level.getBlockState(pos).getBlock()==ChunmingStreetFinish.gateApproach(seed,col.getX(),col.getZ(),run,Math.abs(dx)))apron++;
   if(level.getBlockState(pos.above()).isAir()&&level.getBlockState(pos.above(2)).isAir())usable++;
  }
  System.out.println("GODONE_ROADS_R40 unchangedStreetChunks="+masks+" roadCells="+cells+" northApronActualMaterial="+apron+" northApronTwoAir="+usable+" samples=286");
 }
}
