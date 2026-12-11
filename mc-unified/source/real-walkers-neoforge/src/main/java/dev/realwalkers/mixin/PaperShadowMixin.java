package dev.realwalkers.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.realwalkers.inkpaper.PaperPreview;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Suppress the vanilla circular blob for the one local actor drawn as paper. */
@Mixin(EntityRenderDispatcher.class)
abstract class PaperShadowMixin {
    @Inject(method="renderShadow",at=@At("HEAD"),cancellable=true,require=1)
    private static void inkpaper$hideBlob(PoseStack pose,MultiBufferSource buffers,Entity actor,
                                          float opacity,float partialTick,LevelReader level,float radius,CallbackInfo ci){
        if(PaperPreview.hidesVanillaShadow(actor))ci.cancel();
    }
}
