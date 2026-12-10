package rcmotion.mixin;
import rcmotion.Context;
import com.xtracr.realcamera.RealCameraCore;
import org.joml.Matrix4f;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets="com.xtracr.realcamera.RealCameraCore",remap=false)
abstract class NativeBodyScope {
 @WrapOperation(method="computeCamera",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
 private static void rcmotion_capture(EntityRenderDispatcher dispatcher, Entity entity, double x, double y, double z, float yaw, float delta, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
  Minecraft game=Minecraft.getInstance();
  if(!RealCameraCore.isRendering() || entity!=game.player || entity!=game.getCameraEntity() || !game.options.getCameraType().isFirstPerson()) {
   original.call(dispatcher,entity,x,y,z,yaw,delta,pose,buffers,light);
   return;
  }
  var previous=Context.CAPTURE.get();
  Context.CAPTURE.set(entity.getUUID());
  try {original.call(dispatcher,entity,x,y,z,yaw,delta,pose,buffers,light);}
  finally {if(previous==null)Context.CAPTURE.remove();else Context.CAPTURE.set(previous);}
 }
 @WrapOperation(method="renderCameraEntity",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/entity/EntityRenderDispatcher;render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
 private static void rcmotion_render(EntityRenderDispatcher dispatcher, Entity entity, double x, double y, double z, float yaw, float delta, PoseStack pose, MultiBufferSource buffers, int light, Operation<Void> original) {
  Minecraft game=Minecraft.getInstance();
  if(entity!=game.player || entity!=game.getCameraEntity() || !game.options.getCameraType().isFirstPerson()){
   original.call(dispatcher,entity,x,y,z,yaw,delta,pose,buffers,light);
   return;
  }
  Context.NativeDraw previous=Context.DRAW.get();
  var prefix=new Matrix4f(pose.last().pose()).invert();
  if(!prefix.isFinite()) {
   original.call(dispatcher,entity,x,y,z,yaw,delta,pose,buffers,light);
   return;
  }
  var worldOrigin=entity.getPosition(delta).subtract(x,y,z);
  Context.DRAW.set(new Context.NativeDraw(entity.getUUID(),prefix,worldOrigin));
  try { original.call(dispatcher,entity,x,y,z,yaw,delta,pose,buffers,light); }
  finally { if(previous==null)Context.DRAW.remove();else Context.DRAW.set(previous); }
 }
}
