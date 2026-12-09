package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.state.SlotRef;
import com.pockyl.diegesis.api.station.StationContext;
import com.pockyl.diegesis.api.station.StationLogic;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** Shared server session; the vanilla chest remains the only owner of item stacks. */
final class ChestLogic implements StationLogic {
    ChestLogic(StationContext context) { clearEmptyPoses(context); }
    private static boolean valid(StationContext context) {
        return context.blockEntity() instanceof ChestBlockEntity chest &&
            (context.type().schema()!=ChestStation.LARGE_SCHEMA || ChestStation.partner(chest)!=null);
    }
    @Override public boolean mayPlace(StationContext context, Player player, SlotRef slot, net.minecraft.world.item.ItemStack stack) { return valid(context); }
    @Override public boolean mayTake(StationContext context, Player player, SlotRef slot) { return valid(context); }
    @Override public void onOpen(StationContext context, Player player) {
        if (context.blockEntity() instanceof ChestBlockEntity chest) {
            chest.unpackLootTable(player);
            ChestBlockEntity other = ChestStation.partner(chest);
            if (other != null) other.unpackLootTable(player);
        }
        if (context.state().getControl(ChestStation.OPEN) < 0.5F) {
            context.state().setControl(ChestStation.OPEN, 1F);
            context.level().playSound(null, context.pos(), SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5F, 1F);
        }
    }
    @Override public void onClose(StationContext context, Player player) {
        if (context.users().isEmpty()) {
            context.state().setControl(ChestStation.OPEN, 0F);
            context.level().playSound(null, context.pos(), SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5F, 1F);
        }
    }
    @Override public void tick(StationContext context) { clearEmptyPoses(context); }
    private static void clearEmptyPoses(StationContext context) {
        for (int i=0; i<(context.type().schema()==ChestStation.LARGE_SCHEMA?ChestStation.LARGE_CAPACITY:ChestStation.CAPACITY); i++) {
            SlotRef slot = SlotRef.of(ChestStation.STORAGE, i);
            if (context.state().getItem(slot).isEmpty() && context.state().getPose(slot) != null)
                context.state().setPose(slot, null);
        }
    }
}
