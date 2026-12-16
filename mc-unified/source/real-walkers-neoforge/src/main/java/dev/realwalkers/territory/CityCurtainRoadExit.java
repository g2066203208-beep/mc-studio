package dev.realwalkers.territory;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
/** Opens an exact, verified generated curtain over an existing real road. Does not create a route. */
public final class CityCurtainRoadExit {
 private CityCurtainRoadExit(){}
 private record Edit(BlockPos p,BlockState before,BlockState after){}
 public static int open(ServerLevel l,BlockPos gate,Direction outward,CapitalWard.Volume bounds,
                        Map<BlockPos,BlockState> expectedGeneratedWall,java.util.function.UnaryOperator<BlockState> palette){
  if(!l.getServer().isSameThread()||!outward.getAxis().isHorizontal())return 0;
  var side=outward.getClockWise();
  for(int j=-12;j<=12;j++)for(int w=-4;w<=4;w++){
   var floor=gate.relative(outward,j).relative(side,w).below();
   if(!bounds.contains(floor.getX()+.5,floor.getY(),floor.getZ()+.5)||!l.hasChunkAt(floor))return 0;
   var base=l.getBlockState(floor);
   if(!paved(base)||l.getBlockEntity(floor)!=null)return 0;
   for(int h=1;h<=4;h++){
    var p=floor.above(h);var actual=l.getBlockState(p);if(actual.isAir())continue;
    var old=expectedGeneratedWall.get(p);
    if(Math.abs(j)>3||old==null||!actual.equals(palette.apply(old))||l.getBlockEntity(p)!=null)return 0;
   }
  }
  var changes=new ArrayList<Edit>();
  for(int j=-3;j<=3;j++)for(int w=-5;w<=5;w++)for(int y=0;y<=(Math.abs(w)<=3?8:Math.abs(w)==4?6:5);y++){
   var at=gate.relative(outward,j).relative(side,w).above(y);
   var prior=l.getBlockState(at);if(prior.isAir())continue;
   var old=expectedGeneratedWall.get(at);
   if(old==null||!prior.equals(palette.apply(old))||l.getBlockEntity(at)!=null)return 0;
   changes.add(new Edit(at,prior,Blocks.AIR.defaultBlockState()));
  }
  if(changes.isEmpty())return 0;
  var applied=new ArrayList<Edit>();
  try{
   for(var a:changes){if(!l.getBlockState(a.p).equals(a.before)||!l.setBlock(a.p,a.after,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))
     throw new IllegalStateException("Curtain changed during upgrade");applied.add(a);}
  }catch(RuntimeException ex){
   for(var a:applied.reversed())l.setBlock(a.p,a.before,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
   return 0;
  }
  return changes.size();
 }
 private static boolean paved(BlockState s){
  return s.is(Blocks.PACKED_MUD)||s.is(Blocks.ROOTED_DIRT)||s.is(Blocks.COARSE_DIRT)||
         s.is(Blocks.STONE_BRICKS)||s.is(Blocks.COBBLESTONE)||s.is(Blocks.BRICKS)||s.is(Blocks.POLISHED_ANDESITE);
 }
}
