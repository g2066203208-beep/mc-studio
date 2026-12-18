package dev.realwalkers.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Architectural finish for Chunming's food belt, without moving fields or equipment. */
final class RuralCraftFinish {
    private RuralCraftFinish(){}
    static void build(ChunkAccess c,FoodDistrict.District d,int y){
        var pos=c.getPos();
        int x=pos.getMinBlockX(),z=pos.getMinBlockZ();
        if(!d.fields().isEmpty()&&d.fields().getFirst().equals(pos)){
            for(int u:new int[]{4,7}){
                put(c,x+u,y+1,z+6,Blocks.POLISHED_TUFF);
                put(c,x+u,y+2,z+6,Blocks.STRIPPED_DARK_OAK_WOOD);
                put(c,x+u,y+3,z+7,stair(Blocks.DARK_OAK_STAIRS,Direction.NORTH,Half.TOP));
            }
            for(int u=4;u<=7;u++){
                put(c,x+u,y+4,z+7,stair(Blocks.BRICK_STAIRS,Direction.NORTH,Half.BOTTOM));
                put(c,x+u,y+4,z+8,Blocks.BRICK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
            }
            for(int u:new int[]{2,8})for(int v:new int[]{2,6})put(c,x+u,y+1,z+v,Blocks.CHISELED_TUFF_BRICKS);
            return;
        }
        int i=d.paddocks().indexOf(pos);
        if(i<0||(d.broad()&&i%8!=0&&i%11!=0))return;
        for(int v:new int[]{3,6}){
            put(c,x+4,y+3,z+v,stair(Blocks.SPRUCE_STAIRS,Direction.WEST,Half.TOP));
            put(c,x+6,y+3,z+v,stair(Blocks.SPRUCE_STAIRS,Direction.EAST,Half.TOP));
            put(c,x+5,y+4,z+v,Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X));
        }
        for(int v=3;v<=6;v++){
            put(c,x+3,y+4,z+v,stair(Blocks.DARK_OAK_STAIRS,Direction.EAST,Half.BOTTOM));
            put(c,x+7,y+4,z+v,stair(Blocks.DARK_OAK_STAIRS,Direction.WEST,Half.BOTTOM));
        }
    }
    private static BlockState stair(Block b,Direction face,Half half){
        return b.defaultBlockState().setValue(StairBlock.FACING,face).setValue(StairBlock.HALF,half);
    }
    private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
    private static void put(ChunkAccess c,int x,int y,int z,BlockState b){c.setBlockState(new BlockPos(x,y,z),b,false);}
}
