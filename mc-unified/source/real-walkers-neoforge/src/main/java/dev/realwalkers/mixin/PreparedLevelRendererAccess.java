package dev.realwalkers.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin({ClientLevel.class})
public interface PreparedLevelRendererAccess {
   @Mutable
   @Accessor("levelRenderer")
   void realwalkers$attachLiveRenderer(LevelRenderer var1);
}
