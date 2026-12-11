package dev.realwalkers.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelRenderer.class)
public interface PortalCloudRendererAccess {
    @Accessor("level") void realwalkers$portalCloudLevel(ClientLevel level);
    @Accessor("ticks") void realwalkers$portalCloudTicks(int ticks);
}
