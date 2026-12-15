package dev.realwalkers.wagon;

import dev.ryanhcode.sable.api.block.BlockSubLevelCollisionShape;
import dev.ryanhcode.sable.api.block.BlockWithSubLevelCollisionCallback;
import dev.ryanhcode.sable.api.physics.callback.BlockSubLevelCollisionCallback;
import net.minecraft.core.BlockPos;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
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
public final class WagonTreadBlock extends Block implements BlockSubLevelCollisionShape, BlockWithSubLevelCollisionCallback {
    static final class GroundContact {
        final BlockPos grassAnchor;
        final LongAdder floor=new LongAdder(),other=new LongAdder();
        GroundContact(BlockPos anchor){grassAnchor=anchor.immutable();}
    }
    private static final ConcurrentHashMap<BlockPos,GroundContact> trace=new ConcurrentHashMap<>();
    static GroundContact watch(BlockPos treadPlot,BlockPos grassAnchor){
        var contact=new GroundContact(grassAnchor);watch(treadPlot,contact);return contact;
    }
    static void watch(BlockPos treadPlot,GroundContact counter){trace.put(treadPlot.immutable(),counter);}
    static void stopWatching(BlockPos treadPlot){trace.remove(treadPlot);}
    static final BlockSubLevelCollisionCallback contact=(self,other,normal,speed)->{
        var counter=trace.get(self);
        if(counter!=null){
            if(other!=null&&other.getY()==counter.grassAnchor.getY()&&
                 Math.abs(other.getX()-counter.grassAnchor.getX())<8&&Math.abs(other.getZ()-counter.grassAnchor.getZ())<10)
                counter.floor.increment();
            else counter.other.increment();
        }
        // Observe only; leave original Sable normal, friction, and solidity unchanged.
        return BlockSubLevelCollisionCallback.CollisionResult.NONE;
    };
    @Override public BlockSubLevelCollisionCallback sable$getCallback(){return contact;}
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
        if(Boolean.getBoolean("godone.sableWagonTiledTreadTrial"))evt.register(Registries.BLOCK,WagonTreadCellBlock.ID,WagonTreadCellBlock::new);
    }
    @Override public VoxelShape getSubLevelCollisionShape(BlockGetter level,BlockState state){return solverShape;}
    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.INVISIBLE;}
}
