package dev.realwalkers.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.realwalkers.*;
import net.minecraft.client.model.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class NpcPerformanceRenderMixin {
 @Shadow protected EntityModel<?> model;
 @Inject(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
   at=@At(value="INVOKE",target="Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"),require=1)
 private void godone$performance(LivingEntity shown,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light,CallbackInfo ci){
  if(!(model instanceof HumanoidModel<?> human))return;
  Walker npc=shown instanceof Walker w?w:shown instanceof NpcPerformanceViewAccess a?a.godone$performanceSource():null;
  if(npc!=null)NpcPerformanceClient.motion(npc,human,partial);
 }
 @Inject(method="render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
   at=@At(value="INVOKE",target="Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",shift=At.Shift.AFTER),require=1)
 private void godone$expression(LivingEntity shown,float yaw,float partial,PoseStack stack,MultiBufferSource buffers,int light,CallbackInfo ci){
  if(!(model instanceof HumanoidModel<?> human))return;
  Walker npc=shown instanceof Walker w?w:shown instanceof NpcPerformanceViewAccess a?a.godone$performanceSource():null;
  if(npc!=null)NpcPerformanceClient.face(npc,human,partial,stack,buffers,light);
 }
}
