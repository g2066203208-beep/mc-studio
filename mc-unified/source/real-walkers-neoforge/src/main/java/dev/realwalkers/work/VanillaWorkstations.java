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
    private static final double MAX_REACH = 4.0;
    private record Checked(Failure failure, ChestBlockEntity chest, WorkerInventory worker) {}
    private VanillaWorkstations() {}

    /** Restricted first adapter: explicit job permission, a normal unlocked single chest, and no loot generation. */
    public static Result chest(Walker actor, BlockPos pos, Direction direction,int sourceSlot,int count,Permission permission){
        if (direction == null || permission == null || count <= 0) return new Result(0,Failure.UNAVAILABLE);
        if (actor == null || !(actor.level() instanceof ServerLevel world) || !world.getServer().isSameThread())
            return new Result(0,Failure.UNAVAILABLE);
        if (pos == null) return new Result(0,Failure.UNAVAILABLE);
        if (!permission.permits(actor,world,pos,direction)) return new Result(0,Failure.FORBIDDEN);
        var station=check(actor,pos);
        if (station.failure()!=Failure.NONE) return new Result(0,station.failure());
        var backpack=station.worker().realwalkersWorkInventory();
        return direction==Direction.TAKE?move(station.chest(),sourceSlot,backpack,count):move(backpack,sourceSlot,station.chest(),count);
    }

    /** Read-only diagnostic: no inventory allocation, loot generation, lid opening, or permission grant. */
    public static Failure probe(Walker actor, BlockPos pos) {
        return check(actor,pos).failure();
    }

    private static Checked failed(Failure reason) { return new Checked(reason,null,null); }

    private static Checked check(Walker actor, BlockPos pos) {
        if(actor!=null&&dev.realwalkers.encounter.GodoneRestraints.blocksManualActions(actor))return failed(Failure.FORBIDDEN);
        if(actor==null||!(actor.level() instanceof ServerLevel world)||!world.getServer().isSameThread()
            ||!actor.isAlive()||pos==null||world.isOutsideBuildHeight(pos)||!world.hasChunkAt(pos)
            ||!world.getWorldBorder().isWithinBounds(pos)
            ||!((Object)actor instanceof WorkerInventory worker))return failed(Failure.UNAVAILABLE);
        var attribute=actor.getAttribute(Attributes.BLOCK_INTERACTION_RANGE);
        double reach=attribute==null?MAX_REACH:Math.min(MAX_REACH,attribute.getValue());
        var eye=actor.getEyePosition(); var center=Vec3.atCenterOf(pos);
        if(!Double.isFinite(reach)||reach<=0||center.distanceToSqr(eye)>reach*reach)
            return failed(Failure.OUT_OF_REACH);
        var hit=world.clip(new ClipContext(eye,center,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,actor));
        if(hit.getType()!=HitResult.Type.BLOCK||!hit.getBlockPos().equals(pos))return failed(Failure.OUT_OF_REACH);
        var state=world.getBlockState(pos);
        if(!state.is(Blocks.CHEST)||state.getValue(ChestBlock.TYPE)!=ChestType.SINGLE
            ||!(world.getBlockEntity(pos) instanceof ChestBlockEntity chest)
            ||chest.getClass()!=ChestBlockEntity.class||chest.getLootTable()!=null
            ||!chest.saveWithoutMetadata(world.registryAccess()).getString("Lock").isEmpty()
            ||ChestBlock.getContainer((ChestBlock)state.getBlock(),state,world,pos,false)!=chest)
            return failed(Failure.UNAVAILABLE);
        return new Checked(Failure.NONE,chest,worker);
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
            capacity[i]=dst.getMaxStackSize(from)-before.getCount();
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
