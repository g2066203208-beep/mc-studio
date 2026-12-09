package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.ControlSpec;
import com.pockyl.diegesis.api.state.SlotRules;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.station.StationType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

public final class ChestStation {
    public static final int CAPACITY = 27;
    public static final String STORAGE = "storage";
    public static final String OPEN = "open";
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID, "chest");
    public static final StationSchema SCHEMA = StationSchema.builder()
        .slots(STORAGE, CAPACITY, SlotRules.DEFAULT.placed().kept())
        .control(OPEN, ControlSpec.toggle(false).locked()).build();
    private ChestStation() {}

    static void register() {
        Diegesis.station(ID).blocks(Blocks.CHEST)
            .when(state -> state.getValue(ChestBlock.TYPE) == ChestType.SINGLE)
            .orientation(StationType.Orientation.BLOCK).reach(4.5)
            .hidesBlock().leaveWhenHurt().schema(SCHEMA)
            .openWhen((player, pos, state) -> !player.isShiftKeyDown()
                && player.level().getBlockEntity(pos) instanceof ChestBlockEntity chest
                && chest.canOpen(player)
                && ChestBlock.getContainer((ChestBlock) state.getBlock(), state, player.level(), pos, false) != null)
            .logic(ChestLogic::new).register();
    }
}
