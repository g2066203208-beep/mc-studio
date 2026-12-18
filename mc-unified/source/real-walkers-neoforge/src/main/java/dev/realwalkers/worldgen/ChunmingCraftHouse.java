package dev.realwalkers.worldgen;

import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/** One compact Chunming house study, with a real bedroom, workroom and street frontage. North faces the lane. */
public final class ChunmingCraftHouse {
    private final BlockPos root;
    private final BiConsumer<BlockPos,BlockState> write;
    private ChunmingCraftHouse(BlockPos root,BiConsumer<BlockPos,BlockState> write){this.root=root;this.write=write;}
    public static void build(BlockPos northwestFloor,BiConsumer<BlockPos,BlockState> writer){new ChunmingCraftHouse(northwestFloor,writer).build();}
    private void at(int x,int y,int z,Block b){at(x,y,z,b.defaultBlockState());}
    private void at(int x,int y,int z,BlockState b){write.accept(root.offset(x,y,z),b);}
    private void build(){
        var trim=Blocks.STRIPPED_DARK_OAK_WOOD;
        var fill=Blocks.WHITE_TERRACOTTA;
        for(int z=1;z<=12;z++)for(int x=1;x<=11;x++){
            boolean wall=x==1||x==11||z==1||z==12;
            at(x,0,z,wall?Blocks.STONE_BRICKS:Blocks.SPRUCE_PLANKS);
            if(!(x==2&&z>=5&&z<=8))at(x,5,z,Blocks.SPRUCE_PLANKS);
            if(!wall)continue;
            for(int y=1;y<=10;y++){
                if(z==1&&x==6&&y<=2)continue;
                var body=y<=1?Blocks.STONE_BRICKS:y<=4?Blocks.MUD_BRICKS:fill;
                if(y==5||y==10||x==1&&z==1||x==11&&z==1||x==1&&z==12||x==11&&z==12||
                  (x==1||x==11)&&z==8&&y>=6||z==1&&(x==2||x==10)&&y>=6)body=trim;
                if(z==1&&y==2&&(x==2||x==10))body=Blocks.CHISELED_STONE_BRICKS;
                at(x,y,z,body);
            }
        }
        for(int x=0;x<=12;x++){
            int rise=Math.min(x,12-x);
            for(int z=0;z<=13;z++){
                if((z==1||z==12)&&x>=1&&x<=11)
                    for(int y=11;y<11+rise;y++)
                        at(x,y,z,x==6||x==2||x==10?trim:fill);
                if(x==6)at(x,11+rise,z,Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.DOUBLE));
                else at(x,11+rise,z,Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,x<6?Direction.EAST:Direction.WEST));
                if((z==0||z==13)&&x>0&&x<12)at(x,10+rise,z,Blocks.DARK_OAK_STAIRS.defaultBlockState()
                    .setValue(StairBlock.HALF,Half.TOP).setValue(StairBlock.FACING,x<6?Direction.EAST:Direction.WEST));
            }
        }
        var door=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,Direction.NORTH);
        at(6,1,1,door);at(6,2,1,door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
        at(6,0,0,Blocks.POLISHED_ANDESITE);at(6,3,1,trim);
        for(int x=5;x<=7;x++)at(x,3,0,Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP));
        at(4,3,0,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        at(4,4,0,Blocks.DARK_OAK_FENCE);
        for(int x:new int[]{2,10})at(x,0,0,Blocks.MOSSY_COBBLESTONE);
        window(3,1,2,true);window(8,1,2,true);window(5,1,7,true);
        window(5,12,7,true);window(11,6,2,false);window(11,6,7,false);
        at(6,13,1,Blocks.GLASS_PANE.defaultBlockState().setValue(IronBarsBlock.EAST,true).setValue(IronBarsBlock.WEST,true));
        at(3,1,0,Blocks.SPRUCE_PLANKS);at(3,2,0,Blocks.POTTED_FERN);
        at(9,1,0,Blocks.SPRUCE_PLANKS);at(9,2,0,Blocks.POTTED_POPPY);
        for(int y=1;y<=5;y++)at(2,y,y+3,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.SOUTH));
        for(int z=5;z<=8;z++)at(3,6,z,Blocks.SPRUCE_FENCE);
        // Hearth and masonry flue share a real wall; the raised cap reads from street level.
        for(int y=1;y<=16;y++)for(int z=9;z<=10;z++)at(10,y,z,y==1?Blocks.STONE_BRICKS:Blocks.BRICKS);
        for(int z=9;z<=10;z++)at(10,17,z,Blocks.STONE_BRICK_WALL);
        at(9,1,9,Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING,Direction.WEST));
        at(9,0,10,Blocks.STONE_BRICKS);
        at(8,1,3,Blocks.CRAFTING_TABLE);at(9,1,3,Blocks.BARREL);
        at(5,1,6,Blocks.SPRUCE_FENCE);at(5,2,6,Blocks.SPRUCE_PRESSURE_PLATE);
        at(5,1,7,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.NORTH));
        var bed=Blocks.GREEN_BED.defaultBlockState().setValue(BedBlock.FACING,Direction.SOUTH);
        at(8,6,8,bed);at(8,6,9,bed.setValue(BedBlock.PART,BedPart.HEAD));at(7,6,9,Blocks.BARREL);
        at(4,6,10,Blocks.BOOKSHELF);at(5,6,10,Blocks.BOOKSHELF);at(6,6,10,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,Direction.NORTH));
        at(7,6,7,Blocks.BROWN_CARPET);at(8,6,7,Blocks.BROWN_CARPET);at(5,5,3,Blocks.SPRUCE_PLANKS);
        at(5,4,3,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        at(7,7,9,Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT,true));
    }
    private void window(int x,int z,int y,boolean xAxis){
        var pane=Blocks.GLASS_PANE.defaultBlockState()
            .setValue(IronBarsBlock.EAST,xAxis).setValue(IronBarsBlock.WEST,xAxis)
            .setValue(IronBarsBlock.NORTH,!xAxis).setValue(IronBarsBlock.SOUTH,!xAxis);
        for(int i=0;i<2;i++){
            for(int h=0;h<2;h++)at(x+(xAxis?i:0),y+h,z+(xAxis?0:i),pane);
            at(x+(xAxis?i:0),y-1,z+(xAxis?0:i),Blocks.POLISHED_ANDESITE);
            at(x+(xAxis?i:0),y+2,z+(xAxis?0:i),Blocks.STRIPPED_DARK_OAK_WOOD);
        }
        if(xAxis&&z==1)for(int shutter:new int[]{x-1,x+2})if(shutter>=2&&shutter<=10&&shutter!=6)
            at(shutter,y,0,Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN,true)
                .setValue(TrapDoorBlock.FACING,Direction.NORTH));
    }
}
