package dev.realwalkers.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.chunk.ChunkAccess;

/** A small usable building, kept within the pond's reserved parcels and aligned with its original landing. */
final class FishingHut {
    static final int REVISION=33, GATE_REVISION=34;
    private static final int HALF=4,LENGTH=6;
    private FishingHut(){}
    private record Site(int x,int z,int sign,int start,int trailEnd){
        BlockPos at(int a,int b,int y){return new BlockPos(x+a,y,z+sign*b);}
        Direction land(){return sign>0?Direction.SOUTH:Direction.NORTH;}
    }
    private static Site site(SpringLandscape lake){
        var b=lake.pond;
        if(b==null)return null;
        int sign=lake.landDirection(),z=b.z()+sign*lake.shore(),start=3;
        int required=start+LENGTH+1;
        // Keep every wall, eave and near-bank access tile inside actual reserved dry pond lots.
        for(int a=-HALF-1;a<=HALF+1;a++)for(int k=start-1;k<=required;k++){
            int x=b.x()+a,wz=z+sign*k;
            if(!b.owns(x>>4,wz>>4)||b.shape(x,wz)<1.001)return null;
        }
        int end=required;
        for(int k=required+1;k<=required+14;k++){
            int wz=z+sign*k;
            if(!b.owns((b.x()-1)>>4,wz>>4)||!b.owns((b.x()+1)>>4,wz>>4)
                ||b.shape(b.x(),wz)<1.001)break;
            end=k;
        }
        return new Site(b.x(),z,sign,start,end);
    }
    static CityFirstGenerator.FisherPins pins(SpringLandscape lake,int floor){
        var s=site(lake);
        if(s==null)return null;
        return new CityFirstGenerator.FisherPins(s.at(0,s.start+LENGTH,floor+1),s.at(0,s.start,floor+1),
            s.at(-2,s.start+2,floor+1),s.at(2,s.start+2,floor+1),s.at(-2,s.start+4,floor+1),
            s.at(0,-5,floor+1),s.land());
    }
    static void build(ChunkAccess c,SpringLandscape lake,int y,boolean waterfront){
        var s=site(lake);if(s==null)return;
        var cp=c.getPos();int start=s.start,end=start+LENGTH;
        Direction land=s.land(),water=land.getOpposite();
        for(int x=cp.getMinBlockX();x<=cp.getMaxBlockX();x++)for(int z=cp.getMinBlockZ();z<=cp.getMaxBlockZ();z++){
            int a=x-s.x,b=(z-s.z)*s.sign,d=Math.abs(a);
            if(d>HALF+1||b<-5||b>s.trailEnd)continue;
            if(d<=1&&(b>=0&&b<start||b>end)){
                Block tread=b<start?Blocks.SPRUCE_PLANKS:
                    b==end+1?Blocks.COBBLESTONE:d==0?Blocks.GRAVEL:Blocks.COARSE_DIRT;
                put(c,x,y,z,tread);
                put(c,x,y+1,z,Blocks.AIR);put(c,x,y+2,z,Blocks.AIR);
            }
            if(b==-4||b==-1)if(d==1){
                // Reach the original gravel or clay bed; never obstruct the deck at walking height.
                for(int h=y-1;h>=y-7&&c.getBlockState(new BlockPos(x,h,z)).is(Blocks.WATER);h--)
                    put(c,x,h,z,Blocks.STRIPPED_SPRUCE_LOG);
            }
            if(waterfront&&b>=-1&&b<start&&d<=HALF&&lake.pond.owns(x>>4,z>>4))
                WaterfrontCraft.platformColumn(c,x,y,z,a,b,start,land);
            if(d<=HALF&&b>=start&&b<=end){
                boolean wall=d==HALF||b==start||b==end,ends=b==start||b==end;
                boolean doorway=ends&&a==0;
                put(c,x,y,z,wall?Blocks.COBBLESTONE:Blocks.SPRUCE_PLANKS);
                if(wall)for(int h=1;h<=4;h++){
                    if(doorway&&h<=2)continue;
                    boolean timber=d==HALF&&ends||ends&&d==1||!ends&&(b==start+1||b==end-1);
                    boolean opening=!timber&&!doorway&&(ends&&d==2||!ends&&b==start+3)&&h>=2&&h<=3;
                    if(opening)put(c,x,y+h,z,DenseTownFabric.pane(ends));
                    else if(waterfront)put(c,x,y+h,z,WaterfrontCraft.wall(a,b,h,timber,ends,b==start));
                    else put(c,x,y+h,z,h==1?Blocks.MOSSY_COBBLESTONE:h==4||timber?
                        Blocks.STRIPPED_SPRUCE_WOOD:Blocks.CALCITE);
                }
                if(doorway){
                    var door=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,b==start?water:land);
                    put(c,x,y+1,z,door);put(c,x,y+2,z,door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
                }
                if(waterfront){
                    WaterfrontCraft.roofColumn(c,x,y,z,a,ends,b==start);
                }else{
                    int roof=9-d;
                    if(ends)for(int h=5;h<roof;h++)
                        put(c,x,y+h,z,d==0||h==roof-1?Blocks.STRIPPED_SPRUCE_WOOD:Blocks.CALCITE);
                    if(d==0)put(c,x,y+roof,z,Blocks.DARK_OAK_PLANKS);
                    else put(c,x,y+roof,z,stair(Blocks.DARK_OAK_STAIRS,a<0?Direction.EAST:Direction.WEST));
                }
                if(a==-2&&b==start+2)put(c,x,y+1,z,Blocks.CRAFTING_TABLE);
                if(a==2&&b==start+2){
                    put(c,x,y+1,z,Blocks.BARREL);
                    var n=new CompoundTag();n.putString("id","DUMMY");n.putInt("x",x);n.putInt("y",y+1);n.putInt("z",z);c.setBlockEntityNbt(n);
                }
                if(a==-2&&(b==start+4||b==start+5)){
                    var bed=Blocks.BROWN_BED.defaultBlockState().setValue(BedBlock.FACING,water).setValue(BedBlock.PART,b==start+4?BedPart.HEAD:BedPart.FOOT);
                    put(c,x,y+1,z,bed);
                }
                if(a==2&&b==start+4)put(c,x,y+1,z,stair(Blocks.SPRUCE_STAIRS,land));
                if((a==-1||a==1)&&b==start+1){
                    put(c,x,y+4,z,Blocks.STRIPPED_SPRUCE_WOOD);
                    put(c,x,y+3,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
                }
            }
            // Narrow side drying berth: full real posts on dry footing and net-like bars under a crossbeam.
            if(!waterfront&&a==5&&b>=start+1&&b<=end-1){
                if(b==start+1||b==end-1)
                    for(int h=0;h<=3;h++)put(c,x,y+h,z,h==0?Blocks.COBBLESTONE:Blocks.STRIPPED_SPRUCE_WOOD);
                else{
                    put(c,x,y,z,Blocks.SPRUCE_PLANKS);
                    put(c,x,y+2,z,b==start+3?Blocks.CHAIN:Blocks.IRON_BARS);
                }
                put(c,x,y+3,z,Blocks.STRIPPED_SPRUCE_WOOD.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.Z));
                put(c,x,y+4,z,stair(Blocks.SPRUCE_STAIRS,Direction.WEST));
            }
        }
    }
    static void gateToBank(ChunkAccess c,SpringLandscape lake,int y){
        if(lake==null)return;
        var s=site(lake);
        if(s==null)return;
        var gate=s.at(0,s.trailEnd+1,y+1);
        if((gate.getX()>>4)!=c.getPos().x||(gate.getZ()>>4)!=c.getPos().z)return;
        if(!c.getBlockState(gate).is(Blocks.OAK_FENCE)||!c.getBlockState(gate.above()).isAir())return;
        var inside=gate.relative(s.land());
        if((inside.getX()>>4)!=c.getPos().x||(inside.getZ()>>4)!=c.getPos().z||
            !c.getBlockState(inside).isAir()||!c.getBlockState(inside.above()).isAir())return;
        c.setBlockState(gate,Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING,s.land()),false);
        if(c.getBlockState(inside.below()).is(Blocks.GRASS_BLOCK))
            c.setBlockState(inside.below(),Blocks.GRAVEL.defaultBlockState(),false);
    }
    private static BlockState stair(Block b,Direction d){return b.defaultBlockState().setValue(StairBlock.FACING,d);}
    private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
    private static void put(ChunkAccess c,int x,int y,int z,BlockState s){c.setBlockState(new BlockPos(x,y,z),s,false);}
}
