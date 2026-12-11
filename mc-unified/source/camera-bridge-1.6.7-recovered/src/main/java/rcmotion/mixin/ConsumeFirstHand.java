package rcmotion.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rcmotion.consume.ConsumeScope;

@Mixin({ItemInHandRenderer.class})
abstract class ConsumeFirstHand {
   @Inject(
      method = {"renderArmWithItem"},
      at = {@At("HEAD")},
      cancellable = true
   )
   private void rcmotion_consumingHandOnly(
      AbstractClientPlayer var1,
      float var2,
      float var3,
      InteractionHand var4,
      float var5,
      ItemStack var6,
      float var7,
      PoseStack var8,
      MultiBufferSource var9,
      int var10,
      CallbackInfo var11
   ) {
      if (ConsumeScope.active(var1) && (var4 != var1.getUsedItemHand() || var6.isEmpty() || !ItemStack.isSameItemSameComponents(var6, var1.getUseItem()))) {
         var11.cancel();
      }
   }
}
