package dev.reme.homelights;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(HomeLights.ID)
public final class HomeLights {
    public static final String ID = "yuushya_home_lights";
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    static final Map<String, Supplier<OffLamp>> OFF = new LinkedHashMap<>();

    static {
        for (String name : new String[]{
            "modern_lamp_0", "modern_lamp_1", "modern_lamp_2",
            "modern_lamp_ceiling", "round_ceiling_lamp", "gothic_ceiling_lamp",
            "desk_lamp_0", "desk_lamp_1", "desk_lamp_2"
        }) {
            OFF.put(name, BLOCKS.register(name + "_off", () -> new OffLamp(name)));
        }
    }

    public HomeLights(IEventBus bus) {
        BLOCKS.register(bus);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, HomeLights::rightClick);
    }

    static ResourceLocation originalId(String name) {
        return ResourceLocation.fromNamespaceAndPath("yuushya", name);
    }

    private static Block original(String name) {
        return BuiltInRegistries.BLOCK.get(originalId(name));
    }

    /** Encode the off state in the actual world block palette, not a player or session setting. */
    private static void rightClick(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty()
            || player.isSpectator()) return;
        var level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!level.mayInteract(player, pos)) return;
        BlockState old = level.getBlockState(pos);
        BlockState next;
        boolean lighting;
        if (old.getBlock() instanceof OffLamp lamp) {
            next = lamp.litState(old);
            if (next == null) return;
            lighting = true;
        } else {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(old.getBlock());
            if (!id.getNamespace().equals("yuushya") || !OFF.containsKey(id.getPath())
                || old.getLightEmission() <= 0 || old.hasBlockEntity()) return;
            next = transfer(old, OFF.get(id.getPath()).get().defaultBlockState());
            lighting = false;
        }
        if (!level.isClientSide) {
            if (!level.setBlock(pos, next, Block.UPDATE_ALL)) return;
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.28f, lighting ? 0.65f : 0.50f);
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        event.setCanceled(true);
    }

    private static BlockState transfer(BlockState from, BlockState to) {
        for (Property<?> src : from.getProperties()) {
            Property<?> dst = to.getBlock().getStateDefinition().getProperty(src.getName());
            if (dst != null) to = transferValue(to, dst, valueName(from, src));
        }
        return to;
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    private static <T extends Comparable<T>> BlockState transferValue(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }

    static final class OffLamp extends Block implements SimpleWaterloggedBlock {
        // The supported household blocks have horizontal facing and can be waterlogged. They have no form state.
        private final String name;
        OffLamp(String name) {
            super(BlockBehaviour.Properties.of().strength(0.6f).noOcclusion().dynamicShape()
                .lightLevel(s -> 0).lootFrom(() -> original(name)));
            this.name = name;
            registerDefaultState(stateDefinition.any()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                .setValue(BlockStateProperties.WATERLOGGED, false));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(BlockStateProperties.HORIZONTAL_FACING, BlockStateProperties.WATERLOGGED);
        }

        BlockState litState(BlockState state) {
            if (name == null) return null;
            Block lamp = original(name);
            return lamp.asItem() == Items.AIR ? null : transfer(state, lamp.defaultBlockState());
        }

        @Override public Item asItem() {
            return name == null ? Items.AIR : original(name).asItem();
        }

        @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            BlockState original = litState(state);
            return original == null ? Shapes.empty() : original.getShape(level, pos, ctx);
        }

        @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            BlockState original = litState(state);
            return original == null ? Shapes.empty() : original.getCollisionShape(level, pos, ctx);
        }

        @Override protected FluidState getFluidState(BlockState state) {
            return state.getValue(BlockStateProperties.WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
        }

        @Override protected BlockState updateShape(BlockState state, Direction from, BlockState neighbor, LevelAccessor level,
                                                   BlockPos pos, BlockPos neighborPos) {
            if (state.getValue(BlockStateProperties.WATERLOGGED)) {
                level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            }
            return super.updateShape(state, from, neighbor, level, pos, neighborPos);
        }

        @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            BlockState original = litState(state);
            return original == null || original.canSurvive(level, pos);
        }

        @Override protected BlockState rotate(BlockState state, Rotation rot) {
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING, rot.rotate(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }

        @Override protected BlockState mirror(BlockState state, Mirror mirror) {
            return rotate(state, mirror.getRotation(state.getValue(BlockStateProperties.HORIZONTAL_FACING)));
        }
    }
}
