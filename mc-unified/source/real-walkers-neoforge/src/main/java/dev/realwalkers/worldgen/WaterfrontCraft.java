package dev.realwalkers.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Small working waterfront kit: offset ridge, supported piles, and a roof over the working bay but not the casting lane. */
final class WaterfrontCraft {
    static final int REVISION=35;
    private static final Direction EAST=Direction.EAST,WEST=Direction.WEST;
    private static final int RIDGE=-1;
    private WaterfrontCraft(){}

    static Block wall(int a,int b,int h,boolean timber,boolean end,boolean wetFace){
        if(h==1)return Math.floorMod(2*a+3*b,7)<2?Blocks.MOSSY_COBBLESTONE:Blocks.COBBLESTONE;
        if(timber||h==4)return Blocks.STRIPPED_SPRUCE_WOOD;
        if(wetFace||!end)return Math.floorMod(a+b,7)==0?Blocks.DARK_OAK_PLANKS:Blocks.SPRUCE_PLANKS;
        return h==2?Blocks.SPRUCE_PLANKS:Blocks.TERRACOTTA;
    }

    /** A steeper west pitch and gentler east pitch reduce the exposed gable area; the ridge is a full weather cap. */
    static void roofColumn(ChunkAccess c,int x,int y,int z,int a,boolean end,boolean wetFace){
        int h=8-(a<RIDGE?RIDGE-a:(a-RIDGE+1)/2);
        if(end)for(int k=5;k<h;k++)
            put(c,x,y+k,z,(a==RIDGE||k==h-1)?Blocks.STRIPPED_SPRUCE_WOOD:
                wetFace?Blocks.SPRUCE_PLANKS:Blocks.TERRACOTTA);
        if(a==RIDGE)put(c,x,y+h,z,Blocks.DEEPSLATE_TILES);
        else if(a>RIDGE&&(a&1)==0)put(c,x,y+h,z,Blocks.DEEPSLATE_TILE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
        else put(c,x,y+h,z,Blocks.DEEPSLATE_TILE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,a<RIDGE?EAST:WEST));
    }

    /** Ground piles on the pond bed. All furniture lives to the sides of a three-block lane. */
    static void platformColumn(ChunkAccess c,int x,int y,int z,int a,int b,int start,Direction land){
        int d=Math.abs(a);
        boolean pile=d==4&&(b==-1||b==start-1);
        if(pile){
            for(int h=y-1;h>=y-7;h--){
                var state=c.getBlockState(new BlockPos(x,h,z));
                if(!state.isAir()&&!state.is(Blocks.WATER))break;
                put(c,x,h,z,Blocks.SPRUCE_LOG);
            }
        }
        put(c,x,y,z,d==4?Blocks.STRIPPED_SPRUCE_WOOD:Blocks.SPRUCE_PLANKS);
        if(d>=2){
            if(pile)for(int h=1;h<=3;h++)put(c,x,y+h,z,Blocks.STRIPPED_SPRUCE_WOOD);
            if(b==0&&a==-3)put(c,x,y+1,z,Blocks.CAULDRON);
            if(b==1&&a==3)put(c,x,y+1,z,Blocks.SPRUCE_PLANKS);
            if(b==start-1&&a==3)put(c,x,y+2,z,Blocks.IRON_BARS);
        }
        if(b<0)return;
        if(b==0||b==start-1){
            put(c,x,y+4,z,Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X));
            if(d==3&&b==0)put(c,x,y+3,z,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        }else if(d==4)put(c,x,y+4,z,Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.Z));
        if(b==start-1)put(c,x,y+5,z,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,land));
        else put(c,x,y+5,z,Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
    }

    private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
    private static void put(ChunkAccess c,int x,int y,int z,BlockState state){c.setBlockState(new BlockPos(x,y,z),state,false);}
}
