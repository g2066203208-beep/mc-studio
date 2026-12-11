package rcmotion.mixin;

import com.xtracr.realcamera.RealCameraCore;
import com.xtracr.realcamera.api.BindResult;
import com.xtracr.realcamera.config.BindTarget;
import com.xtracr.realcamera.config.BindTarget.BindConfig;
import com.xtracr.realcamera.util.CameraTransform;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rcmotion.comfort.ComfortScope;

@Mixin(
   value = {RealCameraCore.class},
   remap = false
)
public abstract class ComfortBinding {
   @Shadow
   @Final
   private static CameraTransform smoothedCamera;
   @Shadow
   private static BindResult lastResult;

   @Unique
   private static boolean rcmotion_comfort() {
      Minecraft var0 = Minecraft.getInstance();
      if (ComfortScope.allowed() && lastResult != null && lastResult.available()) {
         BindTarget var1 = lastResult.target;
         BindConfig var2 = var1.bindConfig();
         return ("minecraft_head_2".equals(var1.name()) || "skin_head_2".equals(var1.name()))
            && var2.bindX()
            && var2.bindY()
            && var2.bindZ()
            && var2.bindRotation();
      } else {
         return false;
      }
   }

   @Inject(
      method = {"computeCamera"},
      at = {@At("TAIL")}
   )
   private static void rcmotion_eye(Minecraft var0, float var1, CallbackInfo var2) {
      if (rcmotion_comfort() && var0.player != null) {
         LocalPlayer var3 = var0.player;
         float var4 = var3.getViewYRot(var1);
         float var5 = var3.getViewXRot(var1);
         float var6 = (float)Math.toRadians((double)var4);
         float var7 = (float)Math.toRadians((double)var5);
         Vec3 var8 = new Vec3(-Math.sin((double)var6) * 0.3, (double)var3.getEyeHeight(), Math.cos((double)var6) * 0.3);
         smoothedCamera.lerpPosition(var8, 1.0);
         smoothedCamera.slerpRotation(new Matrix3f().rotationYXZ(-var6, var7, 0.0F), 1.0);
         if (Boolean.getBoolean("rcmotion.comfort.trace")) {
            System.out
               .printf(
                  Locale.ROOT,
                  "RCMCOMFORT,%.4f,%.4f,0,%.5f,%.5f,%.5f,%.4f,%.4f,%.4f%n",
                  var4,
                  var5,
                  var8.x,
                  var8.y,
                  var8.z,
                  var3.getX(),
                  var3.getY(),
                  var3.getZ()
               );
         }
      }
   }

   @Inject(
      method = {"getEulerAngle"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private static void rcmotion_inputRotation(float var0, float var1, float var2, CallbackInfoReturnable<Vec3> var3) {
      if (rcmotion_comfort()) {
         var3.setReturnValue(new Vec3((double)var0, (double)var1, 0.0));
      }
   }
}
