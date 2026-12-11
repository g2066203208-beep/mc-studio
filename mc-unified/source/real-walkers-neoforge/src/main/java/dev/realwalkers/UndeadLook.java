package dev.realwalkers;

import java.util.UUID;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.PlayerSkin.Model;
import net.minecraft.resources.ResourceLocation;

final class UndeadLook {
   private static final PlayerSkin[][] SKINS = new PlayerSkin[3][12];

   private static int index(UUID var0) {
      return Math.floorMod(var0.hashCode(), 12);
   }

   static PlayerSkin skin(UUID var0, int var1) {
      return SKINS[Math.max(1, Math.min(SKINS.length, var1)) - 1][index(var0)];
   }

   static boolean slim(UUID var0) {
      return index(var0) >= 6;
   }

   static {
      for (int var0 = 1; var0 <= SKINS.length; var0++) {
         for (int var1 = 0; var1 < SKINS[var0 - 1].length; var1++) {
            String var2 = var0 == 1 ? "early" : "stage" + var0;
            String var3 = "revenant_" + var2 + "_" + (var1 < 6 ? "wide" : "slim") + "_" + (var1 % 6 + 1) + ".png";
            SKINS[var0 - 1][var1] = new PlayerSkin(
               ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/undead/" + var3),
               null,
               null,
               null,
               var1 < 6 ? Model.WIDE : Model.SLIM,
               true
            );
         }
      }
   }
}
