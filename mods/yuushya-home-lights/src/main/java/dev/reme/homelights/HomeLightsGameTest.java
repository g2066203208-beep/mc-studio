package dev.reme.homelights;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(HomeLights.ID)
@PrefixGameTestTemplate(false)
public final class HomeLightsGameTest {
    private static PlayerInteractEvent.RightClickBlock click(Player p, BlockPos absolute) {
        return NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(p, InteractionHand.MAIN_HAND, absolute,
            new BlockHitResult(Vec3.atCenterOf(absolute), Direction.DOWN, absolute, false)));
    }

    @GameTest(template = "empty", timeoutTicks = 220)
    public static void rightClickChangesWorldLight(GameTestHelper h) {
        // GameTest uses an emitting beacon outside the test fixture as a status marker.
        // Isolate our sample completely so its block light comes only from the lamp.
        for (int x = 0; x < 5; x++) for (int y = 0; y < 5; y++) for (int z = 0; z < 5; z++) {
            if (x == 0 || x == 4 || y == 0 || y == 4 || z == 0 || z == 4) h.setBlock(x, y, z, Blocks.STONE);
        }
        BlockPos rel = new BlockPos(2, 3, 2), abs = h.absolutePos(rel);
        h.assertTrue(HomeLights.OFF.size() == 9, "expect nine household lamp IDs");
        for (var e : HomeLights.OFF.entrySet()) {
            var baseState = BuiltInRegistries.BLOCK.get(HomeLights.originalId(e.getKey())).defaultBlockState();
            h.assertTrue(baseState.getLightEmission() == 15, "original should emit light: " + e.getKey());
            h.assertTrue(e.getValue().get().defaultBlockState().getLightEmission() == 0, "companion should be unlit: " + e.getKey());
        }
        var original = BuiltInRegistries.BLOCK.get(HomeLights.originalId("modern_lamp_ceiling"));
        BlockState on = original.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        var p = h.makeMockServerPlayerInLevel();
        p.setGameMode(GameType.ADVENTURE);
        h.assertTrue(!p.mayBuild(), "test player must not have Adventure building privileges");
        p.setPos(Vec3.atCenterOf(abs.below()));
        h.setBlock(rel, on);
        h.assertTrue(on.getLightEmission() == 15, "original state must emit 15");
        h.runAfterDelay(35, () -> {
            h.assertTrue(h.getLevel().getBrightness(LightLayer.BLOCK, abs.below()) >= 12, "original must illuminate the adjacent cell");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            h.assertTrue(!click(p, abs).isCanceled() && h.getBlockState(rel).is(original), "held item must not toggle");
            p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            h.assertTrue(click(p, abs).isCanceled(), "empty-hand click must be consumed");
            BlockState off = h.getBlockState(rel);
            h.assertTrue(off.getBlock() instanceof HomeLights.OffLamp, "click must turn lamp off");
            h.assertTrue(off.getLightEmission() == 0, "off state must emit zero");
            h.assertTrue(off.getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.EAST, "orientation must be preserved");
            h.runAfterDelay(35, () -> {
                int sample = h.getLevel().getBrightness(LightLayer.BLOCK, abs.below());
                h.assertTrue(sample == 0, "off must remove actual propagated block light, got " + sample);
                h.assertTrue(click(p, abs).isCanceled(), "empty-hand second click must toggle on");
                h.assertTrue(h.getBlockState(rel) == on, "second click must restore exact original state");
                h.runAfterDelay(35, () -> {
                    h.assertTrue(h.getLevel().getBrightness(LightLayer.BLOCK, abs.below()) >= 12, "second click must restore propagated illumination");
                    h.succeed();
                });
            });
        });
    }
}
