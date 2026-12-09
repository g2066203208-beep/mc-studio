package io.github.mcstudio.handsonchest.mixin;

import com.pockyl.diegesis.api.state.SlotStorage;
import com.pockyl.diegesis.api.state.StationHost;
import com.pockyl.diegesis.api.state.StationState;
import io.github.mcstudio.handsonchest.ChestStation;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Positions are additional NBT. Items remain in the vanilla Items tag. Closed chests do not broadcast contents. */
@Mixin(ChestBlockEntity.class)
abstract class ChestStateMixin implements StationHost {
    @Unique private static final String MCSTUDIO_POSES = "mcstudio_handson";
    @Unique private StationState mcstudio$state;
    @Override public StationState stationState() {
        if (mcstudio$state == null) {
            ChestBlockEntity chest = (ChestBlockEntity)(Object)this;
            mcstudio$state = new StationState(ChestStation.SCHEMA);
            mcstudio$state.bindSlots(ChestStation.STORAGE, new SlotStorage() {
                @Override public int size() { return ChestStation.CAPACITY; }
                @Override public ItemStack get(int index) {
                    return chest.getLootTable() != null ? ItemStack.EMPTY : chest.getItem(index);
                }
                @Override public void set(int index, ItemStack stack) {
                    chest.setItem(index, stack);
                    chest.setChanged();
                }
                @Override public boolean mayPlace(int index, ItemStack stack) {
                    return chest.canPlaceItem(index, stack);
                }
            });
        }
        return mcstudio$state;
    }
    @Inject(method="saveAdditional",at=@At("TAIL"))
    private void mcstudio$save(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        if (mcstudio$state == null) return;
        CompoundTag saved = mcstudio$state.save(registries);
        saved.remove("controls"); // an active session is never restored as an open lid after a restart
        tag.put(MCSTUDIO_POSES, saved);
    }
    @Inject(method="loadAdditional",at=@At("TAIL"))
    private void mcstudio$load(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        if (!tag.contains(MCSTUDIO_POSES) && mcstudio$state == null) return;
        stationState().load(tag.getCompound(MCSTUDIO_POSES), registries);
        stationState().pollStorages();
    }
}
