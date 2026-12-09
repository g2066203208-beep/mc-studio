package io.github.mcstudio.handsonchest.mixin;

import java.util.List;
import com.pockyl.diegesis.impl.client.ClientStation;
import io.github.mcstudio.handsonchest.ChestStation;
import io.github.mcstudio.handsonchest.client.ChestInventory;
import net.minecraft.world.entity.player.Inventory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scoped to our station. Remove both drawing AND hit targets of the permanent extra slots.
 *  Pinned Diegesis beta.22 internal hook; recheck on dependency updates. */
@Mixin(targets = "com.pockyl.diegesis.impl.client.focus.HotbarLayout", remap = false)
abstract class ChestHotbarMixin {
    @Shadow @Final private static List<Integer> UPPER;
    @Inject(method = "update", at = @At("TAIL"), remap = false)
    private static void mcstudio$onlyHotbar(ClientStation station, Inventory inventory, int rows, CallbackInfo ci) {
        if (!station.type().id().equals(ChestStation.ID)) return;
        UPPER.clear();
        if (ChestInventory.expanded()) {
            for (int slot = 9; slot < Inventory.INVENTORY_SIZE; slot++) UPPER.add(slot);
        }
    }
}
