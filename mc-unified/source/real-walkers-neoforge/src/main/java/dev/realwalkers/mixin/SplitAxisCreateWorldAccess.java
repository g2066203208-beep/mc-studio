package dev.realwalkers.mixin;

import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(CreateWorldScreen.class)
public interface SplitAxisCreateWorldAccess {
    @Invoker("onCreate") void realwalkers$createSplitSave();
}
