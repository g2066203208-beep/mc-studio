package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.realwalkers.RobotBody;
import dev.realwalkers.RobotBodyRender;
import dev.realwalkers.RobotCameraCapture;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PlayerRenderer.class)
abstract class RobotFirstPersonRenderMixin {
    @WrapOperation(method="renderHand",at=@At(value="INVOKE",target="Lnet/minecraft/client/model/geom/ModelPart;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"))
    private void realwalkers$armMesh(ModelPart layer, PoseStack pose, VertexConsumer vertex, int light, int overlay,
            Operation<Void> drawVanilla, @Local(argsOnly=true) AbstractClientPlayer player,
            @Local(argsOnly=true) MultiBufferSource buffers, @Local(argsOnly=true,ordinal=0) ModelPart arm){
        if(!RobotCameraCapture.PROBE.get()&&RobotBody.active(player)){
            if(layer==arm)RobotBodyRender.drawFirstPersonArm(player,
                arm==((PlayerRenderer)(Object)this).getModel().rightArm,arm,pose,buffers,light,overlay);
            return;
        }
        drawVanilla.call(layer,pose,vertex,light,overlay);
    }
}
