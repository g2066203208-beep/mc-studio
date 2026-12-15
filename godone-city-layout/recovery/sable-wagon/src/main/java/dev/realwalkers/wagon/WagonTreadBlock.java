package dev.realwalkers.wagon;

import dev.ryanhcode.sable.api.block.BlockSubLevelCollisionShape;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Trial-only invisible contact band; the neighbouring actual Create cog remains the visible rotating block. */
@EventBusSubscriber(modid="aeroprobe",bus=EventBusSubscriber.Bus.MOD)
public final class WagonTreadBlock extends Block implements BlockSubLevelCollisionShape {
    private final VoxelShape solverShape;
    static final ResourceLocation LEFT=ResourceLocation.parse("aeroprobe:sable_dev_tread_left");
    static final ResourceLocation RIGHT=ResourceLocation.parse("aeroprobe:sable_dev_tread_right");
    private WagonTreadBlock(boolean left){
        super(BlockBehaviour.Properties.of().strength(2).noOcclusion().dynamicShape());
        VoxelShape shape=Shapes.empty();
        // On the inner adjacent cell, place the 0.22-wide tread against the visible cog face.
        for(var r:WagonWheelTreadLayout.xAbuttingTread(left?.11:.89,.5,.5,.22)){
            shape=Shapes.or(shape,Shapes.box(r.loX(),r.loY(),r.loZ(),r.hiX(),r.hiY(),r.hiZ()));
        }
        solverShape=shape;
    }
    @SubscribeEvent public static void register(RegisterEvent evt){
        if(!Boolean.getBoolean("godone.sableWagonTreadTrial"))return;
        evt.register(Registries.BLOCK,LEFT,()->new WagonTreadBlock(true));
        evt.register(Registries.BLOCK,RIGHT,()->new WagonTreadBlock(false));
    }
    @Override public VoxelShape getSubLevelCollisionShape(BlockGetter level,BlockState state){return solverShape;}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.INVISIBLE;}
}
