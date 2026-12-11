package angelgate;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

public final class PortalBridge {
   private static final Runnable NOOP = () -> {
   };
   private static Function<PortalBridge.Aperture, Runnable> handler = var0 -> NOOP;

   public static void register(Function<PortalBridge.Aperture, Runnable> var0) {
      handler = Objects.requireNonNull(var0);
   }

   static Runnable open(PortalBridge.Aperture var0) {
      return Objects.requireNonNullElse(handler.apply(var0), NOOP);
   }

   private PortalBridge() {
   }

   public static record Aperture(
      ServerLevel source, BlockPos pane, UUID owner, Vec3 origin, Vec3 horizontal, Vec3 vertical, ResourceKey<Level> dimension, Vec3 destination
   ) {
   }
}
