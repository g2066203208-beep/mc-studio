package dev.realwalkers;

import com.mojang.blaze3d.platform.InputConstants.Type;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.EventBusSubscriber.Bus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;

@EventBusSubscriber(
   modid = "realwalkers",
   value = {Dist.CLIENT}
)
public final class AngelHaloLight {
   private static final int MAX_LIGHTS = 8;
   private static final boolean TRACE = Boolean.getBoolean("realwalkers.angel.traceLight");
   private static final double RANGE_SQR = 576.0;
   private static final KeyMapping TOGGLE = new KeyMapping("天使光环动态照明开关", Type.KEYSYM, -1, "Real Walkers");
   private static boolean enabled = readPreference();
   private static final Map<Integer, AngelHaloLight.Active> active = new HashMap<>();
   private static ClientLevel world;
   private static AngelHaloLight.Bridge bridge;
   private static boolean checked;
   private static Method irisInstance;
   private static Method irisUsesShader;
   private static boolean irisChecked;
   private static boolean shaderActive;
   private static int lastShaderCheck = Integer.MIN_VALUE;
   private static int frame;

   private static Path preference() {
      return FMLPaths.CONFIGDIR.get().resolve("realwalkers-halo-dynamic-light.txt");
   }

   private static boolean readPreference() {
      if (Boolean.getBoolean("realwalkers.halo.disableDynamicLight")) {
         return false;
      } else {
         try {
            return !Files.exists(preference()) || Boolean.parseBoolean(Files.readString(preference()).strip());
         } catch (IOException var1) {
            return true;
         }
      }
   }

   public static boolean localTorchFallback() {
      LocalPlayer var0 = Minecraft.getInstance().player;
      return enabled && var0 != null && !var0.isInvisible() && AngelPlayerRanks.angelForm(var0) && shaderInUse();
   }

   private static boolean shaderInUse() {
      LocalPlayer var0 = Minecraft.getInstance().player;
      if (var0 == null) {
         return false;
      } else {
         if (!irisChecked) {
            irisChecked = true;

            try {
               Class var1 = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
               irisInstance = var1.getMethod("getInstance");
               irisUsesShader = var1.getMethod("isShaderPackInUse");
            } catch (LinkageError | ReflectiveOperationException var3) {
            }
         }

         if (irisUsesShader == null) {
            return false;
         } else {
            if (lastShaderCheck == Integer.MIN_VALUE || var0.tickCount < lastShaderCheck || var0.tickCount - lastShaderCheck >= 8) {
               lastShaderCheck = var0.tickCount;

               try {
                  shaderActive = (Boolean)irisUsesShader.invoke(irisInstance.invoke(null));
               } catch (LinkageError | ReflectiveOperationException var2) {
                  shaderActive = false;
               }
            }

            return shaderActive;
         }
      }
   }

   private static AngelHaloLight.Bridge getBridge() {
      if (checked) {
         return bridge;
      } else {
         checked = true;

         try {
            Class var0 = Class.forName("foundry.veil.api.client.render.VeilRenderSystem");
            Class var1 = Class.forName("foundry.veil.api.client.render.light.data.PointLightData");
            Class var2 = Class.forName("foundry.veil.api.client.render.light.data.LightData");
            Class var3 = Class.forName("foundry.veil.api.client.render.light.renderer.LightRenderHandle");
            Method var4 = var0.getMethod("renderer");
            Method var5 = var4.getReturnType().getMethod("getLightRenderer");
            bridge = new AngelHaloLight.Bridge(
               var1.getConstructor(),
               var4,
               var5,
               var5.getReturnType().getMethod("addLight", var2),
               var1.getMethod("setColor", float.class, float.class, float.class),
               var1.getMethod("setRadius", float.class),
               var1.getMethod("setBrightness", float.class),
               var1.getMethod("setPosition", double.class, double.class, double.class),
               var3.getMethod("markDirty"),
               var3.getMethod("isValid"),
               var3.getMethod("free")
            );
         } catch (LinkageError | ReflectiveOperationException var6) {
         }

         return bridge;
      }
   }

   private static void free(AngelHaloLight.Active var0) {
      try {
         if (bridge != null) {
            bridge.free.invoke(var0.handle);
         }
      } catch (ReflectiveOperationException var2) {
      }
   }

   private static void reset(ClientLevel var0) {
      for (AngelHaloLight.Active var2 : active.values()) {
         free(var2);
      }

      active.clear();
      world = var0;
   }

   static void touch(LivingEntity var0, float var1) {
      if (enabled) {
         Minecraft var2 = Minecraft.getInstance();
         if (var2.level != null && var2.player != null && !(var0.distanceToSqr(var2.gameRenderer.getMainCamera().getPosition()) > 576.0)) {
            if (var2.level != world) {
               reset(var2.level);
            }

            AngelHaloLight.Bridge var3 = getBridge();
            if (var3 != null) {
               try {
                  AngelHaloLight.Active var4 = active.get(var0.getId());
                  if (var4 != null && !(Boolean)var3.valid.invoke(var4.handle)) {
                     active.remove(var0.getId());
                     var4 = null;
                  }

                  Vec3 var5 = var0.getPosition(var1);
                  double var6 = var5.x;
                  double var8 = var5.y + (double)var0.getBbHeight() + 0.16;
                  double var10 = var5.z;
                  if (var4 == null) {
                     if (active.size() >= 8) {
                        return;
                     }

                     Object var12 = var3.renderer.invoke(null);
                     if (var12 == null) {
                        return;
                     }

                     Object var13 = var3.rendererLights.invoke(var12);
                     if (var13 == null) {
                        return;
                     }

                     Object var14 = var3.point.newInstance();
                     var3.color.invoke(var14, 1.0F, 0.69F, 0.35F);
                     var3.radius.invoke(var14, 4.0F);
                     var3.brightness.invoke(var14, 0.68F);
                     var3.position.invoke(var14, var6, var8, var10);
                     Object var15 = var3.add.invoke(var13, var14);
                     if (var15 == null) {
                        return;
                     }

                     var4 = new AngelHaloLight.Active(var14, var15);
                     active.put(var0.getId(), var4);
                     if (TRACE) {
                        LogUtils.getLogger().info("Angel Veil light attached, radius=4, entity={}", var0.getId());
                     }
                  }

                  var4.seen = frame;
                  double var19 = var4.x - var6;
                  double var20 = var4.y - var8;
                  double var16 = var4.z - var10;
                  if (!(var19 * var19 + var20 * var20 + var16 * var16 < 4.0E-4)) {
                     var3.position.invoke(var4.data, var6, var8, var10);
                     var3.dirty.invoke(var4.handle);
                     var4.x = var6;
                     var4.y = var8;
                     var4.z = var10;
                  }
               } catch (LinkageError | ReflectiveOperationException var18) {
                  reset(var2.level);
                  bridge = null;
                  LogUtils.getLogger().warn("Angel optional Veil light unavailable: {}", var18.toString());
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void afterSky(RenderLevelStageEvent var0) {
      if (enabled && var0.getStage() == Stage.AFTER_SKY) {
         Minecraft var1 = Minecraft.getInstance();
         if (var1.level != world) {
            reset(var1.level);
         }

         frame++;
         active.values().removeIf(var0x -> {
            if (frame - var0x.seen <= 3) {
               return false;
            } else {
               free(var0x);
               return true;
            }
         });
         LocalPlayer var2 = var1.player;
         if (var2 != null && !var2.isInvisible() && AngelPlayerRanks.angelForm(var2) && !shaderInUse()) {
            touch(var2, var0.getPartialTick().getGameTimeDeltaPartialTick(false));
         }
      }
   }

   @SubscribeEvent
   public static void cleanup(Post var0) {
      Minecraft var1 = Minecraft.getInstance();
      if (world != null && var1.level != world) {
         reset(var1.level);
      }

      while (TOGGLE.consumeClick()) {
         enabled = !enabled;
         if (!enabled) {
            reset(var1.level);
         }

         try {
            Files.writeString(preference(), Boolean.toString(enabled));
         } catch (IOException var3) {
            LogUtils.getLogger().warn("Halo light preference was not written: {}", var3.toString());
         }

         if (var1.player != null) {
            var1.player.displayClientMessage(Component.literal("光环动态照明：" + (enabled ? "开启" : "关闭")), true);
         }
      }
   }

   private static final class Active {
      final Object data;
      final Object handle;
      double x = Double.NaN;
      double y = Double.NaN;
      double z = Double.NaN;
      int seen;

      Active(Object var1, Object var2) {
         this.data = var1;
         this.handle = var2;
      }
   }

   private static record Bridge(
      Constructor<?> point,
      Method renderer,
      Method rendererLights,
      Method add,
      Method color,
      Method radius,
      Method brightness,
      Method position,
      Method dirty,
      Method valid,
      Method free
   ) {
   }

   @EventBusSubscriber(
      modid = "realwalkers",
      value = {Dist.CLIENT},
      bus = Bus.MOD
   )
   public static final class Controls {
      @SubscribeEvent
      public static void key(RegisterKeyMappingsEvent var0) {
         var0.register(AngelHaloLight.TOGGLE);
      }
   }
}
