package rcmotion.mixin;

import com.xtracr.realcamera.compat.DisableHelper;
import com.xtracr.realcamera.compat.DisableHelper.Entry;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import rcmotion.consume.ConsumeScope;

@Mixin(
   value = {Entry.class},
   remap = false
)
abstract class ConsumeHandGate {
   @Inject(
      method = {"disabled"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void rcmotion_allowConsume(Entity var1, CallbackInfoReturnable<Boolean> var2) {
      if ((Object)this == DisableHelper.RENDER_HANDS && var1 instanceof LivingEntity var3 && ConsumeScope.active(var3)) {
         var2.setReturnValue(false);
      }
   }
}
