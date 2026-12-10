package rcmotion;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
public final class Context {
 public record NativeDraw(UUID player, Matrix4f unbind, Vec3 origin) {}
 public static final ThreadLocal<NativeDraw> DRAW = new ThreadLocal<>();
 public static final ThreadLocal<UUID> CAPTURE = new ThreadLocal<>();
 private Context() {}
}
