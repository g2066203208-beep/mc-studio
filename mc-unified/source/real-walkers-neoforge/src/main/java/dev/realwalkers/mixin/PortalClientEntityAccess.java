package dev.realwalkers.mixin;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
@Mixin(Entity.class)
public interface PortalClientEntityAccess {
    @Invoker("setLevel") void realwalkers$setCrossingLevel(Level level);
    @Invoker("unsetRemoved") void realwalkers$reviveCrossingClient();
}
