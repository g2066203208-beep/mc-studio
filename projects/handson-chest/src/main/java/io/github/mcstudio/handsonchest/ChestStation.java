package io.github.mcstudio.handsonchest;

import com.pockyl.diegesis.api.Diegesis;
import com.pockyl.diegesis.api.state.ControlSpec;
import com.pockyl.diegesis.api.state.SlotRules;
import com.pockyl.diegesis.api.state.StationSchema;
import com.pockyl.diegesis.api.station.StationType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import java.util.List;

public final class ChestStation {
    public static final int CAPACITY=27, LARGE_CAPACITY=54;
    public static final String STORAGE="storage", OPEN="open";
    public static final ResourceLocation ID=id("chest"), LARGE_ID=id("large_chest"), TRAPPED_ID=id("trapped_chest"), LARGE_TRAPPED_ID=id("large_trapped_chest");
    public static final StationSchema SCHEMA=schema(CAPACITY), LARGE_SCHEMA=schema(LARGE_CAPACITY);
    private ChestStation() {}
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(HandsOnChest.ID,path); }
    private static StationSchema schema(int size) {
        return StationSchema.builder().slots(STORAGE,size,SlotRules.DEFAULT.placed().kept())
            .control(OPEN,ControlSpec.toggle(false).locked()).build();
    }
    public static boolean ours(ResourceLocation id) {
        return ID.equals(id)||LARGE_ID.equals(id)||TRAPPED_ID.equals(id)||LARGE_TRAPPED_ID.equals(id);
    }
    public static boolean isLarge(BlockState state) {
        return state.hasProperty(ChestBlock.TYPE) && state.getValue(ChestBlock.TYPE)!=ChestType.SINGLE;
    }
    // LEFT connects clockwise: for a north-facing chest its partner is at scene x+16.
    public static BlockPos anchor(BlockGetter level,BlockPos pos,BlockState state) {
        return isLarge(state)&&state.getValue(ChestBlock.TYPE)==ChestType.RIGHT
            ? pos.relative(ChestBlock.getConnectedDirection(state)) : pos;
    }
    public static ChestBlockEntity partner(ChestBlockEntity chest) {
        if (chest.getLevel()==null || !isLarge(chest.getBlockState())) return null;
        BlockState state=chest.getBlockState();
        BlockPos pos=chest.getBlockPos().relative(ChestBlock.getConnectedDirection(state));
        BlockState other=chest.getLevel().getBlockState(pos);
        if (other.getBlock()!=state.getBlock() || !isLarge(other)
                || other.getValue(ChestBlock.TYPE)==state.getValue(ChestBlock.TYPE)
                || other.getValue(ChestBlock.FACING)!=state.getValue(ChestBlock.FACING)
                || !pos.relative(ChestBlock.getConnectedDirection(other)).equals(chest.getBlockPos())) return null;
        return chest.getLevel().getBlockEntity(pos) instanceof ChestBlockEntity second ? second : null;
    }
    private static boolean allowed(Player player,BlockPos pos,BlockState state) {
        if(player.isShiftKeyDown() || !(player.level().getBlockEntity(pos) instanceof ChestBlockEntity chest)
                || !chest.canOpen(player) || ChestBlock.getContainer((ChestBlock)state.getBlock(),state,player.level(),pos,false)==null) return false;
        ChestBlockEntity second=partner(chest);
        return !isLarge(state) || second!=null && second.canOpen(player);
    }
    private static void register(Block block,ResourceLocation id,ResourceLocation largeId) {
        Diegesis.station(id).blocks(block).when(state -> !isLarge(state))
            .orientation(StationType.Orientation.BLOCK).reach(4.5).hidesBlock().leaveWhenHurt()
            .schema(SCHEMA).openWhen(ChestStation::allowed).logic(ChestLogic::new).register();
        Diegesis.station(largeId).blocks(block).when(ChestStation::isLarge)
            .anchor(ChestStation::anchor).hidesBlocks((level,pos) -> {
                BlockState state=level.getBlockState(pos);
                return isLarge(state)?List.of(pos.relative(ChestBlock.getConnectedDirection(state))):List.of();
            }).orientation(StationType.Orientation.BLOCK).reach(5.5).leaveWhenHurt()
            .schema(LARGE_SCHEMA).openWhen(ChestStation::allowed).logic(ChestLogic::new).register();
    }
    static void register() {
        register(Blocks.CHEST,ID,LARGE_ID);
        register(Blocks.TRAPPED_CHEST,TRAPPED_ID,LARGE_TRAPPED_ID);
    }
}
