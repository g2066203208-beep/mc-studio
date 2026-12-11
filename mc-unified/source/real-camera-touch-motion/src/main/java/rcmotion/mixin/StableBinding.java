package rcmotion.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.xtracr.realcamera.RealCameraCore;
import com.xtracr.realcamera.api.BindResult;
import com.xtracr.realcamera.config.BindTarget;
import com.xtracr.realcamera.config.BindTarget.BindConfig;
import com.xtracr.realcamera.util.CameraTransform;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix3fc;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(
   value = {RealCameraCore.class},
   remap = false
)
abstract class StableBinding {
   @Shadow
   @Final
   private static CameraTransform smoothedCamera;
   @Shadow
   private static BindResult lastResult;
   @Unique
   private static float rcmotion_lastYaw = Float.NaN;
   @Unique
   private static float rcmotion_lastPitch = Float.NaN;
   @Unique
   private static long rcmotion_lastSample;
   @Unique
   private static long rcmotion_aimActiveUntil;
   @Unique
   private static boolean rcmotion_hadBinding;

   @Unique
   private static boolean rcmotion_sync(BindResult var0) {
      Minecraft var1 = Minecraft.getInstance();
      if (var0 != null && var0.available() && var1.player != null && var1.getCameraEntity() == var1.player && var1.options.getCameraType().isFirstPerson()) {
         BindTarget var2 = var0.target;
         BindConfig var3 = var2.bindConfig();
         return ("skin_head_2".equals(var2.name()) || "minecraft_head_2".equals(var2.name()))
            && var3.bindX()
            && var3.bindY()
            && var3.bindZ()
            && var3.bindRotation();
      } else {
         return false;
      }
   }

   @WrapOperation(
      method = {"computeCamera"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/xtracr/realcamera/util/CameraTransform;lerpPosition(Lnet/minecraft/world/phys/Vec3;D)V"
      )}
   )
   private static void rcmotion_stablePosition(CameraTransform var0, Vec3 var1, double var2, Operation<Void> var4) {
      long var5 = System.nanoTime();
      long var7 = var5 - rcmotion_lastSample;
      LocalPlayer var9 = Minecraft.getInstance().player;
      if (Boolean.parseBoolean(System.getProperty("rcmotion.pose.stableHead", "true"))
         && rcmotion_hadBinding
         && rcmotion_sync(lastResult)
         && var9 != null
         && var7 > 0L
         && var7 < 300000000L
         && Float.isFinite(rcmotion_lastYaw)) {
         double var10 = (double)Math.max(Math.abs(Mth.wrapDegrees(var9.getYRot() - rcmotion_lastYaw)), Math.abs(var9.getXRot() - rcmotion_lastPitch));
         double var12 = rcmotion_moveWeight(var10, var5);
         double var14 = Math.min(var2, 1.0 - Math.exp(-Math.min((double)var7 * 1.0E-9, 0.065) / 0.095));
         var2 = var14 + (var2 - var14) * var12;
      }

      var4.call(new Object[]{var0, var1, var2});
   }

   @WrapOperation(
      method = {"computeCamera"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/xtracr/realcamera/util/CameraTransform;slerpRotation(Lorg/joml/Matrix3fc;D)V"
      )}
   )
   private static void rcmotion_stableRotation(CameraTransform var0, Matrix3fc var1, double var2, Operation<Void> var4) {
      long var5 = System.nanoTime();
      long var7 = var5 - rcmotion_lastSample;
      rcmotion_lastSample = var5;
      boolean var9 = rcmotion_sync(lastResult);
      LocalPlayer var10 = Minecraft.getInstance().player;
      if (var9 && var10 != null) {
         float var11 = var10.getYRot();
         float var12 = var10.getXRot();
         float var13 = Math.max(Math.abs(Mth.wrapDegrees(var11 - rcmotion_lastYaw)), Math.abs(var12 - rcmotion_lastPitch));
         rcmotion_lastYaw = var11;
         rcmotion_lastPitch = var12;
         boolean var14 = Boolean.parseBoolean(System.getProperty("rcmotion.pose.stableHead", "true"));
         if (var14 && rcmotion_hadBinding && var7 > 0L && var7 < 300000000L && Float.isFinite(var13)) {
            double var15 = rcmotion_moveWeight((double)var13, var5);
            double var17 = 1.0 - Math.exp(-Math.min((double)var7 * 1.0E-9, 0.065) / 0.135);
            var2 = Math.min(var2, var17) + (var2 - Math.min(var2, var17)) * var15;
         }

         rcmotion_hadBinding = true;
         if (Boolean.getBoolean("rcmotion.pose.stabilityTrace")) {
            Quaternionf var20 = new Quaternionf().setFromNormalized(var1);
            Quaternionf var16 = new Quaternionf().setFromNormalized(var0.getRotation());
            Vec3 var21 = lastResult.getPosition();
            Vec3 var18 = var0.getPosition();
            var4.call(new Object[]{var0, var1, var2});
            Quaternionf var19 = new Quaternionf().setFromNormalized(var0.getRotation());
            System.out
               .printf(
                  Locale.ROOT,
                  "RCMSTAB,%d,%.5f,%.5f,%.5f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f%n",
                  var5,
                  var11,
                  var12,
                  var2,
                  var20.x,
                  var20.y,
                  var20.z,
                  var20.w,
                  var19.x,
                  var19.y,
                  var19.z,
                  var19.w,
                  var21.x,
                  var21.y,
                  var21.z,
                  var18.x,
                  var18.y,
                  var18.z,
                  var16.w
               );
         } else {
            var4.call(new Object[]{var0, var1, var2});
         }
      } else {
         rcmotion_lastYaw = Float.NaN;
         rcmotion_lastPitch = Float.NaN;
         rcmotion_aimActiveUntil = 0L;
         rcmotion_hadBinding = false;
         var4.call(new Object[]{var0, var1, var2});
      }
   }

   @Unique
   private static double rcmotion_moveWeight(double var0, long var2) {
      if (var0 >= 0.55) {
         rcmotion_aimActiveUntil = var2 + 160000000L;
      }

      double var4 = Mth.clamp((double)(rcmotion_aimActiveUntil - var2) / 7.0E7, 0.0, 1.0);
      double var6 = Math.max(var4, Mth.clamp((var0 - 0.12) / 1.25, 0.0, 1.0));
      return var6 * var6 * (3.0 - 2.0 * var6);
   }

   @WrapOperation(
      method = {"renderCameraEntity"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/xtracr/realcamera/api/BindResult;getRotation()Lorg/joml/Matrix3f;"
      )}
   )
   private static Matrix3f rcmotion_bodyRotation(BindResult var0, Operation<Matrix3f> var1) {
      return rcmotion_sync(var0) && Boolean.parseBoolean(System.getProperty("rcmotion.pose.syncBody", "true"))
         ? smoothedCamera.getRotation()
         : (Matrix3f)var1.call(new Object[]{var0});
   }

   @WrapOperation(
      method = {"renderCameraEntity"},
      at = {@At(
         value = "INVOKE",
         target = "Lcom/xtracr/realcamera/api/BindResult;getPosition()Lnet/minecraft/world/phys/Vec3;"
      )}
   )
   private static Vec3 rcmotion_bodyPosition(BindResult var0, Operation<Vec3> var1) {
      return rcmotion_sync(var0) && Boolean.parseBoolean(System.getProperty("rcmotion.pose.syncBody", "true"))
         ? smoothedCamera.getPosition()
         : (Vec3)var1.call(new Object[]{var0});
   }
}
