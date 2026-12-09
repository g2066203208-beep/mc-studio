package io.github.mcstudio.handsonchest.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pockyl.diegesis.api.client.DiegesisClient;
import io.github.mcstudio.handsonchest.ChestStation;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntityRenderDispatcher.class)
abstract class ChestRendererMixin {
    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private void mcstudio$hideChest(BlockEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
        if (entity instanceof ChestBlockEntity && DiegesisClient.station(ChestStation.anchor(entity.getLevel(),entity.getBlockPos(),entity.getBlockState()))
                .filter(view -> ChestStation.ours(view.type().id()) && view.isBlockHidden()).isPresent()) ci.cancel();
    }
}
