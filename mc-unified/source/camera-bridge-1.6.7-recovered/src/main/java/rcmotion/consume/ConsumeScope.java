package rcmotion.consume;

import com.xtracr.realcamera.RealCameraCore;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.UseAnim;

public final class ConsumeScope {
   public static boolean active(LivingEntity var0) {
      Minecraft var1 = Minecraft.getInstance();
      if (var1 != null
         && var0 != null
         && var1.player == var0
         && var1.getCameraEntity() == var0
         && var1.options.getCameraType().isFirstPerson()
         && RealCameraCore.isActive()
         && var0.isUsingItem()
         && !var0.getUseItem().isEmpty()) {
         UseAnim var2 = var0.getUseItem().getUseAnimation();
         return var2 == UseAnim.EAT || var2 == UseAnim.DRINK;
      } else {
         return false;
      }
   }
}
