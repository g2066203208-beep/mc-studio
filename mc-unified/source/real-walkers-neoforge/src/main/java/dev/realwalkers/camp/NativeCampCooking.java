package dev.realwalkers.camp;

import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Godone's no-dependency cooking entry point. The caller must have selected
 * its own campfire and moved real inventory food into the actor's hand.
 * Vanilla block entity owns cooking time and item output.
 */
public final class NativeCampCooking {
    public enum Result { STARTED, INELIGIBLE, NO_VANILLA_RECIPE_OR_SPACE }
    private NativeCampCooking() {}

    public static Result tryCook(ServerLevel level, LivingEntity actor, InteractionHand hand,
                                 BlockPos station, BooleanSupplier stillOwnsCampfire) {
        if (actor.level() != level || !actor.isAlive() || actor.isSleeping()
                || actor.position().distanceToSqr(Vec3.atCenterOf(station)) > 9.0
                || !level.hasChunkAt(station) || !stillOwnsCampfire.getAsBoolean()) {
            return Result.INELIGIBLE;
        }
        var state = level.getBlockState(station);
        if (!(state.getBlock() instanceof CampfireBlock) || !state.getValue(CampfireBlock.LIT)
                || !(level.getBlockEntity(station) instanceof CampfireBlockEntity fire)) {
            return Result.INELIGIBLE;
        }
        var held = actor.getItemInHand(hand);
        if (held.isEmpty()) return Result.INELIGIBLE;
        var recipe = fire.getCookableRecipe(held);
        if (recipe.isEmpty() || !fire.placeFood(actor, held, recipe.get().value().getCookingTime())) {
            return Result.NO_VANILLA_RECIPE_OR_SPACE;
        }
        actor.swing(hand, true);
        return Result.STARTED;
    }
}
