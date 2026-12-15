package dev.realwalkers.wagon;

import dev.ryanhcode.sable.api.block.BlockSubLevelCollisionShape;
import dev.ryanhcode.sable.api.block.BlockWithSubLevelCollisionCallback;
import dev.ryanhcode.sable.api.physics.callback.BlockSubLevelCollisionCallback;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.resources.ResourceLocation;

/** Same near-circular Native Sable profile, tiled into local coordinates bounded by each actual block cell. */
public final class WagonTreadCellBlock extends Block implements BlockSubLevelCollisionShape,BlockWithSubLevelCollisionCallback{
    static final ResourceLocation ID=ResourceLocation.parse("aeroprobe:sable_dev_tread_cells");
    static final IntegerProperty SECTOR=IntegerProperty.create("sector",0,17);
    private static final VoxelShape[] shapes=new VoxelShape[18];
    static {
        for(boolean left:new boolean[]{true,false})for(var cell:WagonWheelTreadLayout.partitionYZ(left)){
            VoxelShape volume=Shapes.empty();
            for(var a:cell.localBoxes()) volume=Shapes.or(volume,Shapes.box(a.loX(),a.loY(),a.loZ(),a.hiX(),a.hiY(),a.hiZ()));
            shapes[index(left,cell.y(),cell.z())]=volume;
        }
    }
    private static int index(boolean left,int y,int z){return (left?0:9)+(y+1)*3+z+1;}
    static BlockState state(Block block,boolean left,int y,int z){return block.defaultBlockState().setValue(SECTOR,index(left,y,z));}
    WagonTreadCellBlock(){super(BlockBehaviour.Properties.of().strength(2).noOcclusion().dynamicShape());}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(SECTOR);}
    @Override public VoxelShape getSubLevelCollisionShape(BlockGetter level,BlockState state){var s=shapes[state.getValue(SECTOR)];return s==null?Shapes.empty():s;}
    @Override public BlockSubLevelCollisionCallback sable$getCallback(){return WagonTreadBlock.contact;}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.INVISIBLE;}
}
