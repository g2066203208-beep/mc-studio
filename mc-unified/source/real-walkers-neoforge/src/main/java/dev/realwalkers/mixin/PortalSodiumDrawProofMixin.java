package dev.realwalkers.mixin;

import dev.cloudwindow.PortalDestinationIris;
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.gl.device.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.gl.tessellation.GlTessellation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** QA witness at the actual terrain submission, after Iris has bound its framebuffer. */
@Pseudo
@Mixin(targets="net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer",remap=false)
abstract class PortalSodiumDrawProofMixin {
    @Inject(method="executeDrawBatch",at=@At("HEAD"),require=0)
    private static void realwalkers$beforeTerrainBatch(CommandList cmd,GlTessellation tessellation,MultiDrawBatch batch,CallbackInfo ci){
        if(!batch.isEmpty())PortalDestinationIris.beforeNativeTerrainBatch(batch.size);
    }

    @Inject(method="executeDrawBatch",at=@At("RETURN"),require=0)
    private static void realwalkers$afterTerrainBatch(CommandList cmd,GlTessellation tessellation,MultiDrawBatch batch,CallbackInfo ci){
        PortalDestinationIris.afterNativeTerrainBatch();
    }
}
