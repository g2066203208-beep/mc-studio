package dev.realwalkers;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;

final class AbyssHighFall {
 static final int X=1024,ROOF_BOTTOM=2003,ENTRY_Y=2011,FLOOR=-960;
 static final BlockPos CITY_GATE=new BlockPos(X+12,FLOOR+1,0);
 private AbyssHighFall(){}
 static boolean basin(double x,double z){return Math.abs(x-X)<31&&Math.abs(z)<31;}
 static boolean prepare(ServerLevel l,Block mud){
  if(!l.isInWorldBounds(new BlockPos(X,ENTRY_Y+3,0))||!l.isInWorldBounds(new BlockPos(X,FLOOR,0)))return false;
  if(l.getBlockState(CITY_GATE).is(Blocks.LODESTONE)&&l.getBlockState(new BlockPos(X,ENTRY_Y,0)).is(mud))return true;
  // Never overwrite a player's prior construction in the distant landing site.
  for(int dx=-3;dx<=3;dx++)for(int dz=-3;dz<=3;dz++){
   var col=new BlockPos(X+dx,0,dz);l.getChunkAt(col);
   for(int y:new int[]{FLOOR+1,FLOOR+2,-64,0,64,ROOF_BOTTOM,ENTRY_Y}){
    var old=l.getBlockState(col.atY(y));
    if(!old.isAir()&&!old.is(mud))return false;
   }
  }
  int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
  for(int dx=-6;dx<=6;dx++)for(int dz=-6;dz<=6;dz++){
   if(dx*dx+dz*dz>44)continue;
   for(int y=ROOF_BOTTOM;y<=ENTRY_Y+3;y++){
    // Scalloped lower perimeter, fully solid-looking ten-layer core.
    if(y<ROOF_BOTTOM+2&&Math.max(Math.abs(dx),Math.abs(dz))>4)continue;
    var p=new BlockPos(X+dx,y,dz);if(l.isEmptyBlock(p))l.setBlock(p,mud.defaultBlockState(),flags);
   }
  }
  for(int dx=-18;dx<=18;dx++)for(int dz=-12;dz<=12;dz++){
   if(dx*dx+2*dz*dz>348)continue;
   var p=new BlockPos(X+dx,FLOOR,dz);
   var st=l.getBlockState(p);
   if(!st.isAir()&&!st.is(Blocks.BLACKSTONE))continue;
   Block material=Math.abs(dz)<=1?Blocks.POLISHED_DEEPSLATE:((17*dx+43*dz)&7)<2?Blocks.BASALT:Blocks.BLACKSTONE;
   l.setBlock(p,material.defaultBlockState(),flags);
   if(Math.abs(dz)==3&&dx%6==0&&l.isEmptyBlock(p.above()))l.setBlock(p.above(),Blocks.SOUL_LANTERN.defaultBlockState(),flags);
  }
  for(int dx=11;dx<=13;dx++){
   for(int z:new int[]{-2,2})for(int y=1;y<=4;y++)putAir(l,new BlockPos(X+dx,FLOOR+y,z),Blocks.POLISHED_BLACKSTONE_BRICKS,flags);
   for(int z=-2;z<=2;z++)putAir(l,new BlockPos(X+dx,FLOOR+4,z),Blocks.DEEPSLATE_TILES,flags);
  }
  putAir(l,CITY_GATE,Blocks.LODESTONE,flags);
  return l.getBlockState(CITY_GATE).is(Blocks.LODESTONE)&&l.getBlockState(new BlockPos(X,ENTRY_Y,0)).is(mud)
        &&l.getBlockState(new BlockPos(X,ROOF_BOTTOM,0)).is(mud);
 }
 private static void putAir(ServerLevel l,BlockPos p,Block b,int flags){if(l.isEmptyBlock(p))l.setBlock(p,b.defaultBlockState(),flags);}
}
