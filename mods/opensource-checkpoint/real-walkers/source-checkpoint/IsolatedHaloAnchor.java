package dev.realwalkers;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import com.mojang.math.Axis;
final class IsolatedHaloAnchor {
 static void wingPose(PoseStack pose,LivingEntity entity,float phase,float limbAmount,float flightBlend){
  float ground=1-Math.clamp(flightBlend,0f,1f);
  float move=Math.clamp(limbAmount,0f,1f)*ground;
  float crouch=entity.isCrouching()?ground:0f;
  pose.mulPose(Axis.XP.rotation(.24f*crouch+(float)Math.sin(phase*1.25)*.065f*move));
  pose.mulPose(Axis.ZP.rotation((float)Math.sin(phase*.66)*.075f*move));
 }
 static void draw(int rank,float age,PoseStack pose,MultiBufferSource buffers){
  pose.pushPose();
  try { pose.translate(0,-.69,0); AngelRankHalo.draw(rank,age,pose,buffers); }
  finally { pose.popPose(); }
 }
}
