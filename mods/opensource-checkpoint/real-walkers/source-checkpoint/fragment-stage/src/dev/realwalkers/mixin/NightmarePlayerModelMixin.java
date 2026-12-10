package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.realwalkers.PlayerNightmareRender;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntityRenderer.class)
abstract class NightmarePlayerModelMixin {
    @WrapOperation(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
      at=@At(value="INVOKE",target="Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void realwalkers$nightmare(EntityModel<?> source,PoseStack pose,VertexConsumer v,int light,int overlay,int color,Operation<Void> original,
        @Local(argsOnly=true) LivingEntity entity,@Local(argsOnly=true) MultiBufferSource buffers,@Local(argsOnly=true,ordinal=1) float partial){
        if(entity instanceof AbstractClientPlayer p&&source instanceof PlayerModel<?> model
            && PlayerNightmareRender.draw(p,model,pose,buffers,light,overlay,partial))return;
        original.call(source,pose,v,light,overlay,color);
    }
}
