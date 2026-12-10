package rcmotion.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import rcmotion.Context;
import strm.touchnmotion.interaction.Effector;
import strm.touchnmotion.interaction.InteractionRuntime;
import strm.touchnmotion.wallhand.FenceLean;
import strm.touchnmotion.wallhand.WallHand;
import strm.touchnmotion.wallhand.WallSqueeze;

@Mixin(
   value = {LivingEntityRenderer.class},
   remap = false
)
abstract class PlantedFacing {
   @Unique
   private static LocalPlayer rcmotion_player;
   @Unique
   private static boolean rcmotion_anchored;
   @Unique
   private static float rcmotion_body;
   @Unique
   private static Vec3 rcmotion_lastPos;
   @Unique
   private static int rcmotion_lastActiveTick;
   @Unique
   private static long rcmotion_lastTurnSample;
   @Unique
   private static int rcmotion_turnSign;
   @Unique
   private static float rcmotion_turnVelocity;

   @WrapOperation(
      method = {"render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"},
      at = {@At(
         value = "INVOKE",
         target = "Lnet/minecraft/util/Mth;rotLerp(FFF)F",
         ordinal = 0
      )}
   )
   private float rcmotion_stationaryBody(
      float var1, float var2, float var3, Operation<Float> var4, LivingEntity var5, float var6, float var7, PoseStack var8, MultiBufferSource var9, int var10
   ) {
      float var11 = (Float)var4.call(new Object[]{var1, var2, var3});
      Minecraft var12 = Minecraft.getInstance();
      if (var5 instanceof LocalPlayer var13 && var12.player == var13 && var12.options.getCameraType().isFirstPerson()) {
         UUID var14 = var13.getUUID();
         if (var14.equals(Context.CAPTURE.get()) || Context.DRAW.get() != null && var14.equals(Context.DRAW.get().player())) {
            if (var13 != rcmotion_player) {
               rcmotion_player = var13;
               rcmotion_anchored = false;
               rcmotion_lastPos = var13.position();
               rcmotion_lastActiveTick = var13.tickCount;
            }

            Vec3 var15 = var13.position();
            boolean var16 = var15.distanceToSqr(rcmotion_lastPos) > 1.0E-6 || var13.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4;
            rcmotion_lastPos = var15;
            boolean var17 = InteractionRuntime.bodyWeight(var14) > 0.001F
               || InteractionRuntime.weight(var14, Effector.RIGHT_ARM) > 0.001F
               || InteractionRuntime.weight(var14, Effector.LEFT_ARM) > 0.001F
               || InteractionRuntime.weight(var14, Effector.HEAD) > 0.001F
               || WallSqueeze.isActive(var14);
            boolean var18 = var13.onGround()
               && !var13.isPassenger()
               && !var13.isInWaterOrBubble()
               && !var13.isFallFlying()
               && !var13.isSleeping()
               && !var13.isCrouching()
               && !var13.isUsingItem()
               && !var13.swinging
               && !var12.options.keyUse.isDown()
               && !var12.options.keyAttack.isDown()
               && !var12.options.keyUp.isDown()
               && !var12.options.keyDown.isDown()
               && !var12.options.keyLeft.isDown()
               && !var12.options.keyRight.isDown()
               && !var12.options.keyJump.isDown()
               && !rcmotion_nearUpstreamSupport(var13);
            if (!var16 && !var17 && var18) {
               if (var13.tickCount - rcmotion_lastActiveTick < 4) {
                  return var11;
               }

               if (!rcmotion_anchored) {
                  rcmotion_body = var11;
                  rcmotion_anchored = true;
                  rcmotion_turnSign = 0;
                  rcmotion_turnVelocity = 0.0F;
                  rcmotion_lastTurnSample = System.nanoTime();
               }

               float var19 = Mth.rotLerp(var1, var13.yHeadRotO, var13.yHeadRot);
               if (var14.equals(Context.CAPTURE.get())) {
                  long var20 = System.nanoTime();
                  float var22 = Mth.clamp((float)(var20 - rcmotion_lastTurnSample) * 1.0E-9F, 0.0F, 0.05F);
                  rcmotion_lastTurnSample = var20;
                  float var23 = Mth.wrapDegrees(var19 - rcmotion_body);
                  float var24 = Math.abs(var23);
                  int var25 = var23 < 0.0F ? -1 : 1;
                  if (var24 > 64.0F) {
                     rcmotion_turnSign = var25;
                  } else if (var24 <= 40.0F || rcmotion_turnSign != var25) {
                     rcmotion_turnSign = 0;
                  }

                  float var26 = rcmotion_turnSign == 0 ? 0.0F : (float)var25 * Math.min(135.0F, Math.max(0.0F, var24 - 40.0F) * 5.0F);
                  float var27 = (var26 == 0.0F ? 1000.0F : 650.0F) * var22;
                  rcmotion_turnVelocity = rcmotion_turnVelocity + Mth.clamp(var26 - rcmotion_turnVelocity, -var27, var27);
                  if (rcmotion_turnSign == 0) {
                     rcmotion_turnVelocity = 0.0F;
                  }

                  float var28 = rcmotion_turnSign == var25
                     ? (float)var25 * Math.min(Math.max(0.0F, var24 - 40.0F), Math.max(0.0F, rcmotion_turnVelocity * (float)var25) * var22)
                     : 0.0F;
                  rcmotion_body = Mth.wrapDegrees(rcmotion_body + var28);
               }

               if (Boolean.getBoolean("rcmotion.pose.plantTrace")) {
                  System.out
                     .printf(
                        Locale.ROOT,
                        "RCMPLANT,%d,%s,%.3f,%.3f,%.3f%n",
                        var13.tickCount,
                        var14.equals(Context.CAPTURE.get()) ? "capture" : "body",
                        var19,
                        var11,
                        rcmotion_body
                     );
               }

               return rcmotion_body;
            }

            rcmotion_anchored = false;
            rcmotion_turnSign = 0;
            rcmotion_turnVelocity = 0.0F;
            rcmotion_lastActiveTick = var13.tickCount;
            return var11;
         }

         return var11;
      }

      return var11;
   }

   @Unique
   private static boolean rcmotion_nearUpstreamSupport(LocalPlayer var0) {
      AABB var1 = var0.getBoundingBox();
      if (WallHand.INSTANCE.isEnabled()) {
         AABB var2 = new AABB(var1.minX - 0.54, var1.minY + 0.75, var1.minZ - 0.54, var1.maxX + 0.54, var1.minY + 1.6, var1.maxZ + 0.54);
         if (var0.level().getBlockCollisions(var0, var2).iterator().hasNext()) {
            return true;
         }
      }

      if (!FenceLean.INSTANCE.isEnabled()) {
         return false;
      } else {
         BlockPos var6 = var0.blockPosition();

         for (BlockPos var4 : BlockPos.betweenClosed(var6.offset(-1, -1, -1), var6.offset(1, 0, 1))) {
            Block var5 = var0.level().getBlockState(var4).getBlock();
            if ((var5 instanceof FenceBlock || var5 instanceof FenceGateBlock || var5 instanceof WallBlock)
               && Math.hypot((double)var4.getX() + 0.5 - var0.getX(), (double)var4.getZ() + 0.5 - var0.getZ()) <= 0.68) {
               return true;
            }
         }

         return false;
      }
   }
}
