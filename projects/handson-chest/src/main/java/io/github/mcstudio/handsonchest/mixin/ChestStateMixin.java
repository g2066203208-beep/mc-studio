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
        ChestBlockEntity chest = (ChestBlockEntity)(Object)this;
        boolean large = ChestStation.isLarge(chest.getBlockState());
        var schema = large ? ChestStation.LARGE_SCHEMA : ChestStation.SCHEMA;
        int size = large ? ChestStation.LARGE_CAPACITY : ChestStation.CAPACITY;
        if (mcstudio$state == null || mcstudio$state.schema() != schema) {
            mcstudio$state = new StationState(schema);
            mcstudio$state.bindSlots(ChestStation.STORAGE, new SlotStorage() {
                private ChestBlockEntity owner(int index) {
                    return index < 27 ? chest : ChestStation.partner(chest);
                }
                @Override public int size() { return size; }
                @Override public ItemStack get(int index) {
                    ChestBlockEntity owner = owner(index);
                    return owner == null || owner.getLootTable() != null ? ItemStack.EMPTY : owner.getItem(index % 27);
                }
                @Override public void set(int index, ItemStack stack) {
                    ChestBlockEntity owner = owner(index);
                    if (owner != null) {
                        owner.setItem(index % 27, stack);
                        owner.setChanged();
                    }
                }
                @Override public boolean mayPlace(int index, ItemStack stack) {
                    ChestBlockEntity owner = owner(index);
                    return owner != null && owner.canPlaceItem(index % 27, stack);
                }
            });
        }
        return mcstudio$state;
    }
    @Inject(method="saveAdditional",at=@At("TAIL"))
    private void mcstudio$save(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        if (mcstudio$state == null) return;
        CompoundTag saved = mcstudio$state.save(registries);
        saved.remove("controls");
        saved.putInt("capacity", mcstudio$state.schema()==ChestStation.LARGE_SCHEMA?54:27); // an active session is never restored as an open lid after a restart
        tag.put(MCSTUDIO_POSES, saved);
    }
    @Inject(method="loadAdditional",at=@At("TAIL"))
    private void mcstudio$load(CompoundTag tag, HolderLookup.Provider registries, CallbackInfo ci) {
        if (!tag.contains(MCSTUDIO_POSES) && mcstudio$state == null) return;
        CompoundTag saved=tag.getCompound(MCSTUDIO_POSES);
        int capacity=saved.contains("capacity")?saved.getInt("capacity"):27;
        ChestBlockEntity chest=(ChestBlockEntity)(Object)this;
        if (capacity==(ChestStation.isLarge(chest.getBlockState())?54:27))
            stationState().load(saved, registries);
        stationState().pollStorages();
    }
}
