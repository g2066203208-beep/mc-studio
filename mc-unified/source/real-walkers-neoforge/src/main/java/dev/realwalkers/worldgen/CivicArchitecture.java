package dev.realwalkers.worldgen;

import net.minecraft.core.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Finish the civic architecture without moving doors, workstations, beds or circulation. */
final class CivicArchitecture {
 private CivicArchitecture(){}
 private static Direction in(CivicHallSite s){return Direction.fromDelta(-s.dx(),0,-s.dz());}
 private static Direction lateral(CivicHallSite s){return (s.facing()&12)!=0?Direction.EAST:Direction.SOUTH;}
 private static BlockState stair(Block b,Direction d){return b.defaultBlockState().setValue(StairBlock.FACING,d).setValue(StairBlock.HALF,Half.TOP);}
 private static BlockState pane(Block b,Direction axis){
  boolean x=axis.getAxis()==Direction.Axis.X;
  return b.defaultBlockState().setValue(IronBarsBlock.EAST,x).setValue(IronBarsBlock.WEST,x)
   .setValue(IronBarsBlock.NORTH,!x).setValue(IronBarsBlock.SOUTH,!x);
 }
 private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
 private static void put(ChunkAccess c,int x,int y,int z,BlockState b){c.setBlockState(new BlockPos(x,y,z),b,false);}
 private static BlockState state(ChunkAccess c,int x,int y,int z){return c.getBlockState(new BlockPos(x,y,z));}
 private static boolean glass(BlockState b){return b.getBlock() instanceof StainedGlassBlock||b.is(Blocks.GLASS);}
 private static BlockState lamp(){return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true);}
 private static final Block STONE=Blocks.TUFF_BRICKS, KEY=Blocks.CHISELED_TUFF_BRICKS, STEP=Blocks.TUFF_BRICK_STAIRS;
 static void hall(ChunkAccess c,CivicHallSite s,int y,boolean secure){
  var cp=c.getPos();int w=s.width(),m=w/2,half=w>=64?24:w>=48?19:13,f=w/4,b=f+(w>=64?32:w>=48?26:18)-1;
  int left=m-half,right=m+half-1;
  Direction in=in(s),out=in.getOpposite(),across=lateral(s);
  for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++)for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++){
   int u=s.u(x,z),v=s.v(x,z),d=Math.abs(u-m);
   if(u<left||u>right||v<f-4||v>b)continue;
   if(v==f){
    if(d>=6)for(int h=4;h<=18;h++)if((h<=7||h>=13)&&glass(state(c,x,y+h,z)))put(c,x,y+h,z,pane(Blocks.BROWN_STAINED_GLASS_PANE,across));
    int h=8-Math.max(0,d-1);
    if(d<=4&&!state(c,x,y+h,z).isAir())put(c,x,y+h,z,d==0?KEY:STONE);
    if(d>=6&&(u-left)%8==0)for(int k:new int[]{3,10,12,18})if(!state(c,x,y+k,z).isAir())put(c,x,y+k,z,KEY);
   }
   if(v==f-1&&d>=6){
    int bay=(u-left)%8;
    if(bay>=3&&bay<=5){put(c,x,y+3,z,stair(STEP,out));put(c,x,y+12,z,stair(STEP,out));}
    if(d>=7&&d<=12&&bay==0){put(c,x,y+(secure?6:7),z,lamp());put(c,x,y+(secure?7:8),z,Blocks.CHAIN);}
   }
   if(v==f-3&&(d==5||d==11)&&!state(c,x,y+3,z).isAir()){
    for(int h=3;h<=6;h++)put(c,x,y+h,z,Blocks.STRIPPED_SPRUCE_WOOD);
    put(c,x,y+2,z,KEY);put(c,x,y+7,z,KEY);
   }
   if((u==left||u==right)&&v>=f+3&&v<=b-2){
    int bay=(v-f)%8;
    if(bay==0){put(c,x,y+3,z,KEY);put(c,x,y+12,z,KEY);}
    if(bay>=3&&bay<=5)for(int h=4;h<=17;h++)if((h<=7||h>=13)&&glass(state(c,x,y+h,z)))
      put(c,x,y+h,z,pane(Blocks.BROWN_STAINED_GLASS_PANE,in));
   }
  }
 }
 static final int MONUMENT_REVISION=29;
 static final int HALL_REVISION=30;
 static final int DISTRICT_REVISION=31;
 static final int WATCH_REVISION=32;
 static void church(ChunkAccess c,CivicHallSite s,int y,boolean monument){
  var cp=c.getPos();int w=s.width(),m=w/2,half=w==48?12:9,f=w==48?8:6,b=w-7;
  Direction in=in(s),across=lateral(s);
  for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++)for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++){
   int u=s.u(x,z),v=s.v(x,z),d=Math.abs(u-m);
   if(u<0||u>=w||v<0||v>=w)continue;
   if(v==f-2){
    if(d==3||d==4)for(int h=2;h<=13;h++)if(!state(c,x,y+h,z).isAir())put(c,x,y+h,z,h==3||h==9||h==12?KEY:STONE);
    if(d<=2)for(int h=14;h<=15;h++)if(!state(c,x,y+h,z).isAir())put(c,x,y+h,z,h==15?KEY:STONE);
   }
   if(!monument&&d==half&&v>=f+5&&v<=b-1){
    int bay=(v-f)%8;
    if(bay>=2&&bay<=4)for(int h=4;h<=11;h++)if(glass(state(c,x,y+h,z)))
        put(c,x,y+h,z,pane((h+v+u)%5==0?Blocks.YELLOW_STAINED_GLASS_PANE:Blocks.LIME_STAINED_GLASS_PANE,in));
    if(bay==1||bay==5)for(int h:new int[]{4,11,14})if(!state(c,x,y+h,z).isAir())put(c,x,y+h,z,KEY);
   }
   if(!monument&&d==half+1&&v>=f+5&&v<=b-1){
    int bay=(v-f)%8;var side=u<m?across.getOpposite():across;
    if(bay>=2&&bay<=4)put(c,x,y+3,z,stair(STEP,side));
    if(bay==2){for(int h=4;h<=6;h++)put(c,x,y+h,z,STONE);put(c,x,y+7,z,stepTop(side));}
   }
   if(v==b&&d<=5)for(int h=5;h<=15;h++)if(glass(state(c,x,y+h,z)))
    put(c,x,y+h,z,pane((h+u)%5==0?Blocks.YELLOW_STAINED_GLASS_PANE:Blocks.LIME_STAINED_GLASS_PANE,across));
  }
 }
 // Repeated buttresses set the nave's rhythm before glass or trim is added.
 static void churchMonument(ChunkAccess c,CivicHallSite s,int y){
  var cp=c.getPos();int w=s.width(),m=w/2,half=w==48?12:9,f=w==48?8:6,b=w-7;
  Direction along=in(s),across=lateral(s);
  for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++)for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++){
   int u=s.u(x,z),v=s.v(x,z),d=Math.abs(u-m),r=v-f;
   if(d<half-1||d>half+1||r<2||v>b-1)continue;
   int center=5+8*Math.floorDiv(r-1,8),k=Math.abs(r-center);
   if(k>3||center-3<2||f+center+3>b-1)continue;
   int peak=chapelArch(k),next=k==0?peak:chapelArch(k-1);
   Direction outward=u<m?across.getOpposite():across;
   if(d==half+1){
    if(k==3){
     put(c,x,y,z,Blocks.STONE_BRICKS);
     for(int h=1;h<=12;h++)put(c,x,y+h,z,h<=2?Blocks.STONE_BRICKS:h==3||h==12?KEY:STONE);
     put(c,x,y+13,z,stepTop(outward.getOpposite()));
    }
    continue;
   }
   if(d==half){
    for(int h=1;h<=15;h++){
     if(h>=4&&h<=peak){put(c,x,y+h,z,Blocks.AIR);continue;}
     Block masonry=h<=2?Blocks.STONE_BRICKS:h==3||h==14?Blocks.POLISHED_ANDESITE:Blocks.SMOOTH_SANDSTONE;
     if((h==peak+1&&peak>0)||(k>=1&&h>=4&&h<=next)||(k==0&&h==13))masonry=h==13&&k==0?KEY:STONE;
     put(c,x,y+h,z,masonry);
    }
    continue;
   }
   if(peak>0)put(c,x,y+3,z,Blocks.POLISHED_ANDESITE);
   for(int h=4;h<=12;h++){
    if(h<=peak)put(c,x,y+h,z,pane((k==0&&h>=10||(h+v+u)%7==0)?Blocks.YELLOW_STAINED_GLASS_PANE:Blocks.LIME_STAINED_GLASS_PANE,along));
    else if((k>0&&h<=next)||(h==peak+1&&peak>0))put(c,x,y+h,z,STONE);
   }
  }
 }
 private static int chapelArch(int k){return k==0?12:k==1?11:k==2?9:0;}
 private static BlockState stepTop(Direction d){return STEP.defaultBlockState().setValue(StairBlock.FACING,d);}
 static void precinct(ChunkAccess c,CivicHallSite s,int y,boolean secure){
  var cp=c.getPos();int w=s.width(),m=w/2,front=5,jail=PrecinctBuilding.depth(s)>=48?25:15;
  int end=Math.min(19,jail-4),half=s.size()>=3?14:10,last=PrecinctBuilding.depth(s)-3;
  Direction out=in(s).getOpposite(),across=lateral(s);
  for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++)for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++){
   int u=s.u(x,z),v=s.v(x,z),d=Math.abs(u-m);if(u<0||u>=w||v<0||v>=w)continue;
   if(v==front&&d<=half){
    if(d<=2&&!state(c,x,y+3,z).isAir())put(c,x,y+3,z,d==0?KEY:STONE);
    if(d==2)for(int h=4;h<=7;h++)if(!state(c,x,y+h,z).isAir())put(c,x,y+h,z,h==7?KEY:STONE);
    if(d>=3&&d<=half-2)for(int h=3;h<=6;h++)if(state(c,x,y+h,z).is(Blocks.GLASS))put(c,x,y+h,z,pane(Blocks.GLASS_PANE,across));
    if(d==0){put(c,x,y+7,z,Blocks.WAXED_CUT_COPPER);put(c,x,y+8,z,KEY);}
   }
   if(v==front-1&&d>=4&&d<=half-2){
    if(d%5>=1&&d%5<=3)put(c,x,y+(secure?2:3),z,stair(STEP,out));
    if(d<=6){if(secure&&d==4)put(c,x,y+7,z,Blocks.STRIPPED_DARK_OAK_WOOD);
      else put(c,x,y+7,z,stair(Blocks.DARK_OAK_STAIRS,out));}
    if(d==4)put(c,x,y+6,z,lamp());
   }
   if(d==half&&v>=front+1&&v<end&&(v-front)%4==0)
    for(int h=3;h<=9;h++)if(!state(c,x,y+h,z).isAir())put(c,x,y+h,z,h==3||h==9?KEY:Blocks.STRIPPED_SPRUCE_WOOD);
   if(v==jail&&d<=8){
    if(d<=2&&!state(c,x,y+5,z).isAir())put(c,x,y+5,z,d==0?KEY:STONE);
    if(d==7||d==8){put(c,x,y+2,z,KEY);put(c,x,y+6,z,KEY);}
   }
   if(d==8&&v>=jail&&v<=last&&(v==last||v-jail==5||v-jail==12||v-jail==17)){
    if(!state(c,x,y+2,z).isAir())put(c,x,y+2,z,KEY);
    put(c,x,y+6,z,stair(STEP,u<m?across.getOpposite():across));
   }
  }
 }
 /** The public entrance reads as an office; the holding court uses the city's darker stone. */
 static void precinctDistrict(ChunkAccess c,CivicHallSite s,int y,boolean oldFront){
  var cp=c.getPos();int m=s.width()/2,front=5,half=s.size()>=3?14:10;
  int jail=PrecinctBuilding.depth(s)>=48?25:15;
  Direction out=in(s).getOpposite(),across=lateral(s);
  for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++)for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++){
   int u=s.u(x,z),v=s.v(x,z),d=Math.abs(u-m);
   if(oldFront&&v==front-1&&d>=2&&d<=half-2){
    if(d==4){put(c,x,y+6,z,lamp());put(c,x,y+7,z,Blocks.STRIPPED_DARK_OAK_WOOD);}
    if(d==3||d==half-2){
     put(c,x,y,z,Blocks.STONE_BRICKS);
     for(int h=1;h<=7;h++)put(c,x,y+h,z,h==1||h==7?Blocks.POLISHED_ANDESITE:STONE);
     put(c,x,y+8,z,stair(Blocks.STONE_BRICK_STAIRS,out));
    }else{
     if(d>=6&&d<=half-4){
      put(c,x,y+2,z,stair(Blocks.POLISHED_ANDESITE_STAIRS,out));
      put(c,x,y+7,z,stair(Blocks.POLISHED_ANDESITE_STAIRS,out));
     }
    }
   }
   if(oldFront&&v==front&&d<=half){
    for(int h=3;h<=6;h++)if(state(c,x,y+h,z).is(Blocks.GLASS))
     put(c,x,y+h,z,pane(Blocks.GRAY_STAINED_GLASS_PANE,across));
    if(d>=3&&(d==3||d==half-2||d==half))for(int h=3;h<=9;h++)
     put(c,x,y+h,z,h==3||h==9?KEY:STONE);
    if(d<=2){
     int crest=8-Math.abs(d);
     put(c,x,y+crest,z,d==0?Blocks.WAXED_CUT_COPPER:Blocks.CHISELED_TUFF_BRICKS);
     if(d==0)put(c,x,y+9,z,KEY);
    }
   }
   if(v==jail&&d==5)for(int h=1;h<=6;h++)
    put(c,x,y+h,z,h==1||h==6?Blocks.POLISHED_ANDESITE:Blocks.DEEPSLATE_BRICKS);
   if(v==jail&&d<=2){
    for(int h=3;h<=6;h++)if(!state(c,x,y+h,z).isAir())
     put(c,x,y+h,z,h==5&&d==0?Blocks.CHISELED_DEEPSLATE:h==3&&d==1?Blocks.POLISHED_ANDESITE:Blocks.DEEPSLATE_BRICKS);
   }
   if(v==jail-1&&d==3){
    put(c,x,y,z,Blocks.STONE_BRICKS);
    for(int h=1;h<=5;h++)put(c,x,y+h,z,h==1||h==5?Blocks.POLISHED_ANDESITE:Blocks.DEEPSLATE_BRICKS);
    put(c,x,y+6,z,stair(Blocks.DEEPSLATE_BRICK_STAIRS,out));
   }
  }
 }

}
