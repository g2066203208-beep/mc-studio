package dev.realwalkers.mixin;
import dev.realwalkers.Walker;
import dev.realwalkers.WalkerPlayerView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value=WalkerPlayerView.class,remap=false)
public interface NpcPerformanceViewAccess {
 @Accessor("source") Walker godone$performanceSource();
}
