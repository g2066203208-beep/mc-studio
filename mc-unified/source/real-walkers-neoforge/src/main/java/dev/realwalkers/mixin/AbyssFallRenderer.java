package dev.realwalkers.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.realwalkers.AbyssVeilClient;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerRenderer.class)
abstract class AbyssFallRenderer {
 @Inject(method="setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",at=@At("TAIL"))
 private void godone$faceDown(AbstractClientPlayer actor,PoseStack pose,float age,float yaw,float ticks,float scale,CallbackInfo ci){
  float f=AbyssVeilClient.fallPose(actor);if(f<=0)return;
  pose.translate(0,.80*f,0);
  pose.mulPose(Axis.XP.rotationDegrees(-88*f));
  pose.translate(0,-.80*f,0);
  pose.mulPose(Axis.ZP.rotationDegrees((float)Math.sin(age*.16)*4*f));
 }
}
