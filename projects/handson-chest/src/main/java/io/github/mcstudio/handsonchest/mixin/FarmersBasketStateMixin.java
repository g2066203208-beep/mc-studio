package io.github.mcstudio.handsonchest.mixin;
import com.pockyl.diegesis.api.state.StationHost;
import com.pockyl.diegesis.api.state.StationState;
import com.pockyl.diegesis.api.state.SlotStorage;
import io.github.mcstudio.handsonchest.NativeStations;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Pseudo
@Mixin(targets="vectorwing.farmersdelight.common.block.entity.BasketBlockEntity",remap=false)
abstract class FarmersBasketStateMixin implements StationHost {
    @Unique private StationState mcstudio$station;
    @Override public StationState stationState(){
        if(mcstudio$station==null){
            var c=(RandomizableContainerBlockEntity)(Object)this;
            mcstudio$station=new StationState(NativeStations.BASKET);
            mcstudio$station.bindSlots(NativeStations.STORAGE,new SlotStorage(){
                public int size(){return 27;}
                public ItemStack get(int i){return c.getLootTable()!=null?ItemStack.EMPTY:c.getItem(i);}
                public void set(int i,ItemStack stack){c.setItem(i,stack);c.setChanged();}
                public boolean mayPlace(int i,ItemStack stack){return c.canPlaceItem(i,stack);}
            });
        }
        return mcstudio$station;
    }
    @Inject(method="saveAdditional",at=@At("TAIL"),remap=false)
    private void mcstudio$save(CompoundTag tag,HolderLookup.Provider lookup,CallbackInfo ci){
        if(mcstudio$station!=null)tag.put("mcstudio_handson",mcstudio$station.save(lookup));
    }
    @Inject(method="loadAdditional",at=@At("TAIL"),remap=false)
    private void mcstudio$load(CompoundTag tag,HolderLookup.Provider lookup,CallbackInfo ci){
        if(tag.contains("mcstudio_handson"))stationState().load(tag.getCompound("mcstudio_handson"),lookup);
    }
}
