package rcmotion.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rcmotion.Context;
import rcmotion.consume.ConsumeScope;

@Mixin({ItemInHandLayer.class})
abstract class ConsumeWorldItem {
   @Inject(
      method = {"renderArmWithItem"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void rcmotion_noDuplicateItem(
      LivingEntity var1, ItemStack var2, ItemDisplayContext var3, HumanoidArm var4, PoseStack var5, MultiBufferSource var6, int var7, CallbackInfo var8
   ) {
      Context.NativeDraw var9 = Context.DRAW.get();
      if (var9 != null && var9.player().equals(var1.getUUID()) && ConsumeScope.active(var1)) {
         HumanoidArm var10 = var1.getUsedItemHand() == InteractionHand.MAIN_HAND ? var1.getMainArm() : var1.getMainArm().getOpposite();
         if (var4 == var10) {
            var8.cancel();
         }
      }
   }
}
