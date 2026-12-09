package io.github.mcstudio.handsonchest.mixin;
import com.pockyl.diegesis.api.state.StationHost;
import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.diegesis.api.state.SlotStorage;
import io.github.mcstudio.handsonchest.NativeStations;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
@Pseudo
@Mixin(targets="com.github.ysbbbbbb.kaleidoscopecookery.blockentity.decoration.FruitBasketBlockEntity",remap=false)
abstract class FruitBasketStateMixin implements StationHost {
    @Shadow(remap=false) public abstract ItemStackHandler getItems();
    @Unique private StationState mcstudio$station;
    @Override public StationState stationState(){
        if(mcstudio$station==null){
            var handler=getItems();
            if(handler.getSlots()!=8)throw new IllegalStateException("Unsupported native storage capacity");
            var entity=(BlockEntity)(Object)this;
            mcstudio$station=new StationState(NativeStations.FRUIT);
            mcstudio$station.bindSlots(NativeStations.STORAGE,new SlotStorage(){
                public int size(){return 8;}
                public ItemStack get(int i){return handler.getStackInSlot(i);}
                public void set(int i,ItemStack stack){
                    handler.setStackInSlot(i,stack);
                    entity.setChanged();
                    var level=entity.getLevel();
                    if(level!=null&&!level.isClientSide){
                        var state=entity.getBlockState();
                        level.sendBlockUpdated(entity.getBlockPos(),state,state,Block.UPDATE_ALL);
                    }
                }
                public boolean mayPlace(int i,ItemStack stack){return handler.isItemValid(i,stack);}
                public int limit(int i,ItemStack stack){return Math.min(64,handler.getSlotLimit(i));}
            });
        }
        return mcstudio$station;
    }
}
