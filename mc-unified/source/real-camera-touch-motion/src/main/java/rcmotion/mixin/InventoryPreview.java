package rcmotion.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import traben.entity_model_features.EMFAnimationApi;

@Mixin({InventoryScreen.class})
abstract class InventoryPreview {
   @Unique
   private static boolean rcmotion_installedInventoryPreview;
   @Unique
   private static boolean rcmotion_inventoryPreviewScoped;

   @WrapMethod(
      method = {"renderEntityInInventory"}
   )
   private static void rcmotion_inventoryModel(
      GuiGraphics var0, float var1, float var2, float var3, Vector3f var4, Quaternionf var5, Quaternionf var6, LivingEntity var7, Operation<Void> var8
   ) {
      Minecraft var9 = Minecraft.getInstance();
      if (var9.player == var7 && var9.screen instanceof InventoryScreen) {
         rcmotion_installInventoryListener();
         boolean var10 = rcmotion_inventoryPreviewScoped;
         rcmotion_inventoryPreviewScoped = true;

         try {
            var8.call(new Object[]{var0, var1, var2, var3, var4, var5, var6, var7});
         } finally {
            rcmotion_inventoryPreviewScoped = var10;
         }
      } else {
         var8.call(new Object[]{var0, var1, var2, var3, var4, var5, var6, var7});
      }
   }

   @Unique
   private static void rcmotion_installInventoryListener() {
      if (!rcmotion_installedInventoryPreview) {
         rcmotion_installedInventoryPreview = true;

         try {
            EMFAnimationApi.registerVanillaModelCondition(
               var0 -> rcmotion_inventoryPreviewScoped && Minecraft.getInstance().player != null && var0 == Minecraft.getInstance().player
            );
         } catch (LinkageError | Exception var1) {
            LoggerFactory.getLogger("Native Motion Inventory").warn("Could not set preview model independently; world camera is unchanged", var1);
         }
      }
   }
}
