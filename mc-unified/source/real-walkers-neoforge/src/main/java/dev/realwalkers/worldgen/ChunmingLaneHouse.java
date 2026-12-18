package dev.realwalkers.worldgen;

import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

/** Single street-house study. North faces the lane; the main ridge runs east to west. */
public final class ChunmingLaneHouse {
    private static final Direction N=Direction.NORTH,S=Direction.SOUTH;
    private static final Block TIMBER=Blocks.STRIPPED_SPRUCE_WOOD, LIME=Blocks.CALCITE, STONE=Blocks.TUFF_BRICKS;
    private final BlockPos base;
    private final BiConsumer<BlockPos,BlockState> write;
    private ChunmingLaneHouse(BlockPos base,BiConsumer<BlockPos,BlockState> write){this.base=base;this.write=write;}
    public static void build(BlockPos p,BiConsumer<BlockPos,BlockState> writer){build(p,writer,true);}
    static void build(BlockPos p,BiConsumer<BlockPos,BlockState> writer,boolean secure){new ChunmingLaneHouse(p,writer).build(secure);}
    public static BlockPos door(BlockPos p){return p.offset(3,1,3);}
    public static BlockPos bed(BlockPos p){return p.offset(8,5,10);}
    public static BlockPos landing(BlockPos p){return p.offset(2,5,9);}
    private void set(int x,int y,int z,Block b){set(x,y,z,b.defaultBlockState());}
    private void set(int x,int y,int z,BlockState b){write.accept(base.offset(x,y,z),b);}
    private void floor(int x,int z,boolean wall){
        set(x,0,z,wall?STONE:Blocks.SPRUCE_PLANKS);
        if(!(x==2&&z>=6&&z<=8))set(x,4,z,Blocks.SPRUCE_PLANKS);
    }
    private void build(boolean secure){
        for(int z=1;z<=12;z++)for(int x=1;x<=11;x++){
            boolean facade=z==1, side=x==1||x==11, wall=facade||side||z==12;
            floor(x,z,wall);
            if(wall)for(int y=1;y<=8;y++){
                boolean entry=facade&&x>=2&&x<=4&&y<=3;
                if(entry)continue;
                boolean frame=y==4||y==8||side&&(facade||z==12)||facade&&y>=5&&(x==5||x==10);
                set(x,y,z,frame?TIMBER:y==1?STONE:y<=3?Blocks.PACKED_MUD:LIME);
            }
        }
        // A three-wide covered entry; only the actual hall door is inset.
        for(int x=2;x<=4;x++)for(int z=1;z<=2;z++)
            set(x,0,z,x==3?Blocks.POLISHED_ANDESITE:Blocks.TUFF_BRICKS);
        for(int x:new int[]{2,4})for(int y=1;y<=3;y++)set(x,y,3,y==1?STONE:TIMBER);
        var door=Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,N);
        set(3,1,3,door);set(3,2,3,door.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
        set(3,3,3,TIMBER);
        set(2,3,1,TIMBER);set(4,3,1,TIMBER);
        set(3,3,1,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,N).setValue(StairBlock.HALF,Half.TOP));
        set(2,3,2,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
        for(int z=1;z<=2;z++)set(5,1,z,STONE);
        // Shallow brick-red apron near the door and a separate two-bay work window.
        set(3,0,0,Blocks.POLISHED_ANDESITE);
        set(2,0,0,Blocks.ANDESITE);set(4,0,0,Blocks.ANDESITE);
        glazed(7,2,1,3,true);
        set(9,1,0,Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF,Half.TOP));
        set(7,1,0,Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF,Half.TOP));
        set(8,0,0,Blocks.MOSSY_COBBLESTONE);
        glazed(3,6,1,2,false);glazed(7,6,1,2,false);glazed(11,6,5,1,false);
        glazed(8,6,12,2,false);
        var sill=Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,secure?SlabType.TOP:SlabType.BOTTOM);
        set(3,5,0,sill);set(4,5,0,sill);
        set(3,6,0,Blocks.POTTED_POPPY);set(4,6,0,Blocks.POTTED_FERN);
        // Low, stepped gable. Clay accents are restricted to the lower weathered eave.
        for(int z=0;z<=13;z++){
            int d=Math.min(z,13-z);
            int rise=(d+1)/2+(d==6?1:0);
            int y=8+rise;
            for(int x=0;x<=12;x++){
                if((x==1||x==11)&&z>=1&&z<=12)
                    for(int k=9;k<y;k++)set(x,k,z,(z==5||z==8)?TIMBER:LIME);
                boolean end=x==0||x==12;
                boolean chimney=(x==9||x==10)&&(z==9||z==10);
                if(chimney)continue;
                var tread=end?Blocks.DARK_OAK_STAIRS:d<=1?Blocks.BRICK_STAIRS:Blocks.DEEPSLATE_TILE_STAIRS;
                var slab=end?Blocks.DARK_OAK_SLAB:d<=1?Blocks.BRICK_SLAB:Blocks.DEEPSLATE_TILE_SLAB;
                if(d%2==1&&d!=5)set(x,y,z,slab);
                else set(x,y,z,tread.defaultBlockState().setValue(StairBlock.FACING,z<7?S:N));
                if(d==6)set(x,y+1,z,end?Blocks.DARK_OAK_SLAB:Blocks.DEEPSLATE_TILE_SLAB);
            }
        }
        // The small dormer is off-centre and sits within the roof, not above a second full facade.
        for(int x=2;x<=6;x++)for(int z=1;z<=4;z++){
            int rise=Math.min(x-2,6-x);
            if(z==1&&x>=3&&x<=5){
                for(int y=9;y<=9+rise;y++)set(x,y,z,x==4&&y<=10?pane(true):LIME.defaultBlockState());
            }
            set(x,10+rise,z,Blocks.BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,x<4?Direction.EAST:Direction.WEST));
        }
        for(int y=1;y<=13;y++)for(int z=9;z<=10;z++)for(int x=9;x<=10;x++){
            if(y==1&&z==9&&x==9)continue;
            set(x,y,z,y<=1?STONE:y%4==0?Blocks.MUD_BRICKS:Blocks.BRICKS);
        }
        for(int x=9;x<=10;x++)for(int z=9;z<=10;z++)set(x,14,z,Blocks.POLISHED_ANDESITE_SLAB);
        set(9,1,9,Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING,N));
        set(8,0,9,Blocks.POLISHED_ANDESITE);set(9,0,8,Blocks.POLISHED_ANDESITE);
        set(9,1,4,Blocks.CRAFTING_TABLE);set(10,1,4,Blocks.BARREL);
        set(5,1,7,Blocks.SPRUCE_FENCE);set(5,2,7,Blocks.SPRUCE_PRESSURE_PLATE);
        set(5,1,8,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,N));
        for(int y=1;y<=4;y++)set(2,y,y+4,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,S));
        for(int z=6;z<=8;z++)set(3,5,z,Blocks.SPRUCE_FENCE);
        var bed=Blocks.GREEN_BED.defaultBlockState().setValue(BedBlock.FACING,S);
        set(8,5,9,bed);set(8,5,10,bed.setValue(BedBlock.PART,BedPart.HEAD));
        set(7,5,10,Blocks.BARREL);set(7,6,10,Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.LIT,true));
        set(4,5,10,Blocks.BOOKSHELF);set(5,5,10,Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING,N));
        set(8,5,7,Blocks.RED_CARPET);set(7,5,7,Blocks.RED_CARPET);
        set(6,3,5,Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true));
    }
    private static BlockState pane(boolean xAxis){
        return Blocks.GLASS_PANE.defaultBlockState().setValue(IronBarsBlock.EAST,xAxis).setValue(IronBarsBlock.WEST,xAxis)
            .setValue(IronBarsBlock.NORTH,!xAxis).setValue(IronBarsBlock.SOUTH,!xAxis);
    }
    private void glazed(int x,int y,int z,int width,boolean work){
        boolean xAxis=x!=11;
        for(int i=0;i<width;i++){
            int wx=x+(xAxis?i:0),wz=z+(xAxis?0:i);
            set(wx,y-1,wz,Blocks.POLISHED_ANDESITE);
            set(wx,y,wz,pane(xAxis));
            if(!work)set(wx,y+1,wz,pane(xAxis));
        }
    }
}
