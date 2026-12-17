package dev.realwalkers;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.*;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;

/** Renders a small mouth and brow layer without replacing the user's skin or native eye/blink frames. */
public final class NpcPerformanceClient {
 private static final RenderType INK=RenderType.entityCutoutNoCull(ResourceLocation.withDefaultNamespace("textures/misc/white.png"));
 private static NpcPerformance.Pose pose(Walker npc,float partial){
  if(!npc.isAlive()||npc.isSleeping()||npc.isPassenger()||npc.isLawfullyRestrained()||npc.isInWater()||npc.isInvisible()||
     npc.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())>42*42)return null;
  var token=npc.npcPerformance();int id=NpcPerformance.unpack(token);if(id==0)return null;
  float age=(float)(npc.level().getGameTime()-NpcPerformance.start(token))+partial;if(age<0||age>=NpcPerformance.duration(id))return null;
  return NpcPerformance.sample(id,age);
 }
 public static void motion(Walker npc,HumanoidModel<?> m,float partial){
  var p=pose(npc,partial);if(p==null)return;
  boolean moving=npc.walkAnimation.speed(partial)>.23f;
  boolean hands=!npc.nativePerformanceHandsBusy()&&!npc.isUsingItem()&&!npc.swinging&&!moving;
  float strength=moving?.35f:1;
  m.head.xRot+=p.headX()*strength;m.head.yRot+=p.headY()*strength;m.head.zRot+=p.headZ()*strength;m.hat.copyFrom(m.head);
  if(!moving&&!npc.isUsingItem()){m.body.xRot+=p.bodyX();m.body.yRot+=p.bodyY();m.body.zRot+=p.bodyZ();}
  if(hands){
   if(npc.getMainHandItem().isEmpty()){m.rightArm.xRot+=p.rightX();m.rightArm.yRot+=p.rightY();m.rightArm.zRot+=p.rightZ();}
   if(npc.getOffhandItem().isEmpty()){m.leftArm.xRot+=p.leftX();m.leftArm.yRot+=p.leftY();m.leftArm.zRot+=p.leftZ();}
  }
  if(m instanceof PlayerModel<?> skin){
   skin.jacket.copyFrom(m.body);skin.rightSleeve.copyFrom(m.rightArm);skin.leftSleeve.copyFrom(m.leftArm);
  }
 }
 public static void face(Walker npc,HumanoidModel<?> m,float partial,PoseStack stack,MultiBufferSource buffers,int light){
  var p=pose(npc,partial);if(p==null)return;
  if(!npc.getItemBySlot(EquipmentSlot.HEAD).isEmpty()||npc.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())>15*15)return;
  stack.pushPose();m.head.translateAndRotate(stack);
  var out=buffers.getBuffer(INK);var v=stack.last();
  if(Math.abs(p.mouth())>.13f){
   float w=.054f,h=.014f+Math.min(.025f,Math.abs(p.mouth())*.041f);
   pixel(v,out,-w,-.082f,w,-.082f+h,light,82,35,43);
   float dy=p.mouth()>.20f?-.018f:.017f;
   pixel(v,out,-.075f,-.082f+dy,-w,-.067f+dy,light,82,35,43);
   pixel(v,out,w,-.082f+dy,.075f,-.067f+dy,light,82,35,43);
  }
  if(Math.abs(p.brow())>.23f){
   float y=-.191f,delta=p.brow()<0?.015f:-.012f;
   pixel(v,out,-.143f,y,-.081f,y+.013f,light,62,38,34);
   pixel(v,out,-.081f,y+delta,-.051f,y+delta+.013f,light,62,38,34);
   pixel(v,out,.081f,y,.143f,y+.013f,light,62,38,34);
   pixel(v,out,.051f,y+delta,.081f,y+delta+.013f,light,62,38,34);
  }
  stack.popPose();
 }
 private static void pixel(PoseStack.Pose p,VertexConsumer c,float x,float y,float xx,float yy,int light,int r,int g,int b){
  pt(p,c,x,yy,0,1,light,r,g,b);pt(p,c,xx,yy,1,1,light,r,g,b);pt(p,c,xx,y,1,0,light,r,g,b);pt(p,c,x,y,0,0,light,r,g,b);
 }
 private static void pt(PoseStack.Pose p,VertexConsumer c,float x,float y,float u,float v,int light,int r,int g,int b){
  c.addVertex(p,x,y,-.283f).setColor(r,g,b,255).setUv(u,v).setOverlay(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p,0,0,-1);
 }
}
