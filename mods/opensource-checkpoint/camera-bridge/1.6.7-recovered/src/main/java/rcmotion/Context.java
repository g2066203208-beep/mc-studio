package rcmotion;

import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public final class Context {
   public static final ThreadLocal<Context.NativeDraw> DRAW = new ThreadLocal<>();
   public static final ThreadLocal<UUID> CAPTURE = new ThreadLocal<>();

   private Context() {
   }

   public static record NativeDraw(UUID player, Matrix4f unbind, Vec3 origin) {
   }
}
