package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.client.model.EntityModel;

final class TouchReadback {
   private static final boolean ENABLED = Boolean.getBoolean("realwalkers.touchTrace");
   private static Method balance;
   private static Method weight;
   private static Method hint;
   private static boolean attempted;
   private static Method emfAnimated;
   private static Method emfCustomized;
   private static String lastEmf;
   private static int remaining = 250;

   static void record(Walker var0, EntityModel<?> var1) {
      if (ENABLED && remaining > 0 && var0.tickCount % 8 == 0) {
         if (!attempted) {
            attempted = true;

            try {
               Class var2 = Class.forName("traben.entity_model_features.EMFAnimationApi", false, TouchReadback.class.getClassLoader());
               emfAnimated = var2.getMethod("isModelAnimatedByEMF", EntityModel.class);
               emfCustomized = var2.getMethod("isModelCustomizedByEMF", EntityModel.class);
            } catch (LinkageError | ReflectiveOperationException var6) {
            }

            try {
               Class var7 = Class.forName("strm.touchnmotion.footgrounding.compat.FootGrounding", false, TouchReadback.class.getClassLoader());
               balance = var7.getMethod("catwalk", UUID.class);
               weight = var7.getMethod("supportWeight", UUID.class);
               hint = var7.getMethod("terrainHint", UUID.class);
               LogUtils.getLogger().info("[Real Walkers] Touch native readback methods found");
            } catch (LinkageError | ReflectiveOperationException var5) {
               LogUtils.getLogger().info("[Real Walkers] Touch native readback unavailable: {}", var5.toString());
            }
         }

         if (emfAnimated != null && emfCustomized != null) {
            try {
               String var8 = "customized=" + emfCustomized.invoke(null, var1) + " animated=" + emfAnimated.invoke(null, var1);
               if (!var8.equals(lastEmf)) {
                  lastEmf = var8;
                  LogUtils.getLogger().info("[Real Walkers] Native EMF player model uuid={} {}", var0.getUUID(), var8);
               }
            } catch (LinkageError | ReflectiveOperationException var4) {
               emfAnimated = null;
            }
         }

         if (balance != null && weight != null && hint != null) {
            try {
               UUID var9 = var0.getUUID();
               LogUtils.getLogger()
                  .info(
                     "[Real Walkers] native Touch uuid={} tick={} x={} y={} z={} support={} balance={} terrain={}",
                     new Object[]{
                        var9,
                        var0.tickCount,
                        var0.getX(),
                        var0.getY(),
                        var0.getZ(),
                        weight.invoke(null, var9),
                        balance.invoke(null, var9),
                        Arrays.toString((float[])hint.invoke(null, var9))
                     }
                  );
               remaining--;
            } catch (LinkageError | ReflectiveOperationException var3) {
               LogUtils.getLogger().warn("[Real Walkers] Touch native readback failed: {}", var3.toString());
               balance = null;
            }
         }
      }
   }
}
