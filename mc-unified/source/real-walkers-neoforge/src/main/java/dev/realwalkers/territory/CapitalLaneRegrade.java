package dev.realwalkers.territory;

import java.util.*;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** Finish only the surveyed pedestrian strip, never a carriage corridor or occupied frontage. */
public final class CapitalLaneRegrade {
 private CapitalLaneRegrade(){}
 private record Edit(BlockPos p,BlockState before,BlockState after){}
 public static int pave(ServerLevel l,CapitalShoulderInfill.Rect lane,boolean northSouth,int y,
       BiPredicate<Integer,Integer> allowed){
   if(!l.getServer().isSameThread())return 0;
   var edits=new ArrayList<Edit>();
   for(int z=lane.z();z<=lane.south();z++)for(int x=lane.x();x<=lane.east();x++){
     var p=new BlockPos(x,y,z);if(!allowed.test(x,z)||l.getChunkSource().getChunkNow(x>>4,z>>4)==null)return 0;
     var before=l.getBlockState(p);
     if(!(before.is(Blocks.GRASS_BLOCK)||before.is(Blocks.DIRT)||before.is(Blocks.STONE_BRICKS)||
        before.is(Blocks.POLISHED_ANDESITE)||before.is(Blocks.ANDESITE)||before.is(Blocks.COBBLESTONE)
        ||before.is(Blocks.SMOOTH_STONE)))return 0;
     if(l.getBlockEntity(p)!=null||!l.isEmptyBlock(p.above())||!l.isEmptyBlock(p.above(2)))return 0;
     boolean edge=northSouth?(x==lane.x()||x==lane.east()):(z==lane.z()||z==lane.south());
     var next=(edge?Blocks.COBBLESTONE:Blocks.STONE_BRICKS).defaultBlockState();
     if(before!=next)edits.add(new Edit(p,before,next));
   }
   var done=new ArrayList<Edit>();
   for(var e:edits){
     if(l.getBlockState(e.p)!=e.before||!l.setBlock(e.p,e.after,Block.UPDATE_CLIENTS)){
       for(var d:done.reversed())l.setBlock(d.p,d.before,Block.UPDATE_CLIENTS);
       return 0;
     }
     done.add(e);
   }
   return done.size();
 }
}
