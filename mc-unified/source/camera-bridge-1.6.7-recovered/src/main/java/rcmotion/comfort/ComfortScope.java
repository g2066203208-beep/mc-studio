package rcmotion.comfort;

import com.xtracr.realcamera.RealCameraCore;
import com.xtracr.realcamera.config.BindTarget;
import com.xtracr.realcamera.config.BindTarget.BindConfig;
import net.minecraft.client.Minecraft;

public final class ComfortScope {
   public static boolean allowed() {
      Minecraft var0 = Minecraft.getInstance();
      if (Boolean.parseBoolean(System.getProperty("rcmotion.comfort.enabled", "true"))
         && var0 != null
         && var0.player != null
         && var0.getCameraEntity() == var0.player
         && var0.options.getCameraType().isFirstPerson()
         && RealCameraCore.isActive()) {
         BindTarget var1 = RealCameraCore.currentTarget();
         if (var1 == null) {
            return false;
         } else {
            BindConfig var2 = var1.bindConfig();
            return ("minecraft_head_2".equals(var1.name()) || "skin_head_2".equals(var1.name()))
               && var2.bindX()
               && var2.bindY()
               && var2.bindZ()
               && var2.bindRotation();
         }
      } else {
         return false;
      }
   }
}
