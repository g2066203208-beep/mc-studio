package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.util.function.Function;
import net.neoforged.fml.ModList;

final class GreetingEmfPriority {
   private static final boolean VANILLA_FALLBACK = Boolean.getBoolean("realwalkers.greetingVanillaModel");
   private static final boolean TRACE = Boolean.getBoolean("realwalkers.greetingTrace");
   private static boolean attempted;
   private static final Function<Object, Boolean> ACTIVE_WAVE = var0 -> {
      if (var0 instanceof WalkerPlayerView var1 && var1.nativeGreetingDrawing() && WalkerPlayerView.backsTrackedWalker(var1)) {
         return true;
      }

      return false;
   };

   static void install() {
      if (!attempted) {
         attempted = true;
         if (ModList.get().isLoaded("entity_model_features")) {
            try {
               Class var0 = Class.forName("traben.entity_model_features.EMFAnimationApi", false, GreetingEmfPriority.class.getClassLoader());
               boolean var1 = (Boolean)var0.getMethod("registerPauseCondition", Function.class).invoke(null, ACTIVE_WAVE);
               if (TRACE) {
                  LogUtils.getLogger().info("[Real Walkers Greeting Client] EMF scoped pause registered={}", var1);
               }

               if (VANILLA_FALLBACK || !var1) {
                  vanilla(var0);
               }
            } catch (NoSuchMethodException var3) {
               try {
                  vanilla(Class.forName("traben.entity_model_features.EMFAnimationApi", false, GreetingEmfPriority.class.getClassLoader()));
               } catch (LinkageError | RuntimeException | ReflectiveOperationException var2) {
                  LogUtils.getLogger().warn("[Real Walkers Greeting Client] No compatible scoped EMF priority hook", var2);
               }
            } catch (LinkageError | RuntimeException | ReflectiveOperationException var4) {
               LogUtils.getLogger().warn("[Real Walkers Greeting Client] Unable to install scoped EMF priority hook", var4);
            }
         }
      }
   }

   private static void vanilla(Class<?> var0) throws ReflectiveOperationException {
      boolean var1 = (Boolean)var0.getMethod("registerVanillaModelCondition", Function.class).invoke(null, ACTIVE_WAVE);
      if (TRACE) {
         LogUtils.getLogger().info("[Real Walkers Greeting Client] EMF scoped original player model fallback registered={}", var1);
      }
   }
}
