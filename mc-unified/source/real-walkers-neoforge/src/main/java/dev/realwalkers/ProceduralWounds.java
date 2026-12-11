package dev.realwalkers;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.UUID;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.PlayerSkin.Model;
import net.minecraft.resources.ResourceLocation;

final class ProceduralWounds {
   private static final LinkedHashMap<UUID, PlayerSkin> CACHE = new LinkedHashMap<>(384, 0.75F, true);
   private static final Set<UUID> BROKEN = new HashSet<>();
   private static final int[][] COLOR = new int[][]{{0, 0, 0}, {66, 39, 36}, {129, 54, 45}, {91, 59, 46}, {190, 174, 140}, {237, 227, 192}};
   private static final int LIMIT = 256;

   static PlayerSkin skin(UUID var0, int var1) {
      if (var1 != 1) {
         return UndeadLook.skin(var0, var1);
      } else {
         Minecraft var2 = Minecraft.getInstance();
         if (!var2.isSameThread()) {
            return UndeadLook.skin(var0, var1);
         } else {
            PlayerSkin var3 = CACHE.get(var0);
            if (var3 != null && var2.getTextureManager().getTexture(var3.texture()) instanceof DynamicTexture) {
               return var3;
            } else if (BROKEN.contains(var0)) {
               return UndeadLook.skin(var0, var1);
            } else {
               boolean var4 = UndeadLook.slim(var0);
               String var5 = var4 ? "slim" : "wide";
               ResourceLocation var6 = ResourceLocation.withDefaultNamespace("textures/entity/player/" + var5 + "/" + (var4 ? "alex" : "steve") + ".png");
               ResourceLocation var7 = ResourceLocation.fromNamespaceAndPath("realwalkers", "generated/undead/" + var0);

               try {
                  PlayerSkin var38;
                  try (InputStream var8 = var2.getResourceManager().open(var6)) {
                     NativeImage var9 = NativeImage.read(var8);
                     boolean var10 = false;

                     try {
                        if (var9.getWidth() != 64 || var9.getHeight() != 64) {
                           throw new IllegalStateException("expected 64x64 model skin");
                        }

                        for (WoundLayout.Cut var12 : WoundLayout.make(var0, var4)) {
                           for (int var13 = 0; var13 < var12.h(); var13++) {
                              for (int var14 = 0; var14 < var12.w(); var14++) {
                                 int var15 = var12.pixels()[var13][var14];
                                 if (var15 != 0) {
                                    int var16 = var12.x() + var14;
                                    int var17 = var12.y() + var13;
                                    WoundLayout.Part var18 = var12.p();
                                    int[] var19 = COLOR[var15];
                                    int var20 = (var18.u() + var16 * 3 + var18.v() + var17 * 7 ^ var0.hashCode()) & 7;
                                    var9.setPixelRGBA(
                                       var18.u() + var16, var18.v() + var17, 0xFF000000 | var19[2] + var20 << 16 | var19[1] + var20 << 8 | var19[0] + var20
                                    );
                                    int var21 = var18.ou() + var16;
                                    int var22 = var18.ov() + var17;
                                    int var23 = var9.getPixelRGBA(var21, var22);
                                    if (var15 == 2 && (var20 & 3) == 0 && var23 >>> 24 > 127) {
                                       int var24 = (var23 & 0xFF) * 2 / 3;
                                       int var25 = (var23 >>> 8 & 0xFF) / 2;
                                       int var26 = (var23 >>> 16 & 0xFF) / 2;
                                       var9.setPixelRGBA(var21, var22, 0xFF000000 | var26 << 16 | var25 << 8 | var24);
                                    } else {
                                       var9.setPixelRGBA(var21, var22, 0);
                                    }
                                 }
                              }
                           }
                        }

                        var2.getTextureManager().register(var7, new DynamicTexture(var9));
                        var10 = true;
                     } finally {
                        if (!var10) {
                           var9.close();
                        }
                     }

                     PlayerSkin var36 = new PlayerSkin(var7, null, null, null, var4 ? Model.SLIM : Model.WIDE, true);
                     CACHE.put(var0, var36);

                     while (CACHE.size() > 256) {
                        Iterator var37 = CACHE.entrySet().iterator();
                        Entry var39 = (Entry)var37.next();
                        var2.getTextureManager().release(((PlayerSkin)var39.getValue()).texture());
                        var37.remove();
                     }

                     var38 = var36;
                  }

                  return var38;
               } catch (Exception var35) {
                  if (BROKEN.size() < 256) {
                     BROKEN.add(var0);
                  }

                  return UndeadLook.skin(var0, var1);
               }
            }
         }
      }
   }
}
