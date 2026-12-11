package dev.realwalkers.work;

import dev.realwalkers.Walker;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class VanillaWorkstations {
    public enum Direction { TAKE, STORE }
    public enum Failure { NONE, FORBIDDEN, UNAVAILABLE, OUT_OF_REACH, EMPTY, NO_SPACE }
    public record Result(int moved, Failure failure) { }
    @FunctionalInterface public interface Permission {
        boolean permits(Walker actor, ServerLevel world, BlockPos station, Direction direction);
    }
    private VanillaWorkstations() {}

    /** Restricted first adapter: explicit job permission, a normal unlocked single chest, and no loot generation. */
    public static Result chest(Walker actor, BlockPos pos, Direction direction,int sourceSlot,int count,Permission permission){
        if(!(actor.level() instanceof ServerLevel world)||!world.getServer().isSameThread()||!actor.isAlive()
            ||direction==null||permission==null||pos==null||!world.hasChunkAt(pos)
            ||!world.getWorldBorder().isWithinBounds(pos))return new Result(0,Failure.UNAVAILABLE);
        if(!permission.permits(actor,world,pos,direction))return new Result(0,Failure.FORBIDDEN);
        var reach=actor.getAttribute(Attributes.BLOCK_INTERACTION_RANGE);
        var eye=actor.getEyePosition(); var center=Vec3.atCenterOf(pos);
        if(reach==null||center.distanceToSqr(eye)>reach.getValue()*reach.getValue())
            return new Result(0,Failure.OUT_OF_REACH);
        var hit=world.clip(new ClipContext(eye,center,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,actor));
        if(hit.getType()!=HitResult.Type.BLOCK||!hit.getBlockPos().equals(pos))return new Result(0,Failure.OUT_OF_REACH);
        var state=world.getBlockState(pos);
        if(!state.is(Blocks.CHEST)||state.getValue(ChestBlock.TYPE)!=ChestType.SINGLE
            ||!(world.getBlockEntity(pos) instanceof ChestBlockEntity chest)||chest.getLootTable()!=null
            ||!chest.saveWithoutMetadata(world.registryAccess()).getString("Lock").isEmpty()
            ||ChestBlock.getContainer((ChestBlock)state.getBlock(),state,world,pos,false)!=chest)
            return new Result(0,Failure.UNAVAILABLE);
        var backpack=((WorkerInventory)(Object)actor).realwalkersWorkInventory();
        return direction==Direction.TAKE?move(chest,sourceSlot,backpack,count):move(backpack,sourceSlot,chest,count);
    }

    static Result move(Container src,int index,Container dst,int requested){
        if(src==dst||index<0||index>=src.getContainerSize()||requested<=0)
            return new Result(0,Failure.UNAVAILABLE);
        var from=src.getItem(index);
        if(from.isEmpty())return new Result(0,Failure.EMPTY);
        int size=dst.getContainerSize();
        int[] capacity=new int[size];
        boolean[] empty=new boolean[size];
        for(int i=0;i<size;i++){
            var before=dst.getItem(i);
            empty[i]=before.isEmpty();
            if ((!empty[i]&&!ItemStack.isSameItemSameComponents(from,before))||!dst.canPlaceItem(i,from)) continue;
            capacity[i]=Math.min(dst.getMaxStackSize(),from.getMaxStackSize())-before.getCount();
        }
        int[] additions=InventoryTransferPlan.allocate(from.getCount(),requested,capacity,empty);
        int moved=0;
        for(int i=0;i<size;i++){
            int add=additions[i];
            if(add==0)continue;
            dst.setItem(i,from.copyWithCount(dst.getItem(i).getCount()+add));
            moved+=add;
        }
        if(moved==0)return new Result(0,Failure.NO_SPACE);
        src.removeItem(index,moved);
        src.setChanged();dst.setChanged();
        return new Result(moved,Failure.NONE);
    }
}
