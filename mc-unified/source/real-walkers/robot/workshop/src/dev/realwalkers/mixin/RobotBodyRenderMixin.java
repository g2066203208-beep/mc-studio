package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.realwalkers.RobotBody;
import dev.realwalkers.RobotCameraCapture;
import dev.realwalkers.RobotBodyRender;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(LivingEntityRenderer.class)
abstract class RobotBodyRenderMixin {
    @Inject(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",at=@At("HEAD"),cancellable=true)
    private void realwalkers$empty(LivingEntity e,float yaw,float pt,PoseStack p,MultiBufferSource b,int l,CallbackInfo ci){
        if(!RobotCameraCapture.PROBE.get()&&RobotBody.empty(e))ci.cancel();
    }
    @WrapOperation(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
        at=@At(value="INVOKE",target="Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void realwalkers$robot(EntityModel<?> model,PoseStack p,VertexConsumer v,int l,int o,int c,Operation<Void> orig,
            @Local(argsOnly=true) LivingEntity e,@Local(argsOnly=true) MultiBufferSource b){
        if(!RobotCameraCapture.PROBE.get()&& model instanceof HumanoidModel<?> humanoid&&RobotBodyRender.draw(e,humanoid,p,b,l,o))return;
        orig.call(model,p,v,l,o,c);
    }
}
