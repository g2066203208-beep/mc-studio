package dev.realwalkers.mixin;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(AbstractClientPlayer.class)
public interface PortalClientPlayerLevelAccess {
    @Mutable @Accessor("clientLevel") void realwalkers$setActualClientLevel(ClientLevel level);
}
