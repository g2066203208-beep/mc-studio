package dev.realwalkers.territory;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;

/** Same opt-in claim data as the natural-spawn rule. Only entry from outside is denied. */
@EventBusSubscriber(modid = "realwalkers")
public final class TerritoryMonsterBarrier {
    private TerritoryMonsterBarrier() {}

    private static boolean applies(Entity entity) {
        return entity instanceof Mob && entity.level() instanceof ServerLevel level
            && level.dimension().equals(Level.OVERWORLD) && entity.getType().getCategory() == MobCategory.MONSTER;
    }

    public static Vec3 clip(Entity entity, Vec3 movement) {
        movement=CapitalWard.clip(entity,movement);
        if (!applies(entity) || (movement.x == 0 && movement.z == 0)) return movement;
        var mask = TerritoryNaturalSpawns.protectedChunks();
        if (mask.isEmpty()) return movement;
        double fraction = TerritoryBoundaryTrace.allowedFraction(mask::contains, entity.getX(), entity.getZ(), movement.x, movement.z);
        return fraction < 1 ? new Vec3(movement.x * fraction, movement.y, movement.z * fraction) : movement;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void teleport(EntityTeleportEvent event) {
        var entity = event.getEntity();
        if (!applies(entity)) return;
        var mask = TerritoryNaturalSpawns.protectedChunks();
        if (!mask.isEmpty() && !TerritoryBoundaryTrace.isClaimed(mask::contains, entity.getX(), entity.getZ())
            && TerritoryBoundaryTrace.isClaimed(mask::contains, event.getTargetX(), event.getTargetZ())) {
            event.setCanceled(true);
        }
    }
}
