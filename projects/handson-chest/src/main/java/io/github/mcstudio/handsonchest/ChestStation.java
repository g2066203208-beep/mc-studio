package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.station.MenuBinding;
import com.pockyl.diegesis.api.station.StationType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;

/** The server's vanilla chest menu owns every stack. No duplicate inventory or custom item packets. */
final class ChestStation {
    static final int CAPACITY = 27;
    static final String STORAGE = "storage";
    private ChestStation() {}

    static void register() {
        Diegesis.station(ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID, "chest"))
            .blocks(Blocks.CHEST)
            .when(state -> state.getValue(ChestBlock.TYPE) == ChestType.SINGLE)
            .orientation(StationType.Orientation.BLOCK)
            .reach(4.5)
            .schema(StationSchema.builder().slots(STORAGE, CAPACITY).build())
            .menu(MenuBinding.of(MenuType.GENERIC_9x3).slots(STORAGE, 0, CAPACITY).build())
            .openWhen((player, pos, state) -> !player.isShiftKeyDown())
            .register();
    }
}
