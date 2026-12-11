package dev.realwalkers;

import bmc_re.better_mob_combat.api.MobCombatState;
import net.bettercombat.api.MinecraftClient_BetterCombat;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;

final class WingCombatSignal {
   private static final boolean BETTER = ModList.get().isLoaded("bettercombat");
   private static final boolean MOB = BETTER && ModList.get().isLoaded("better_mob_combat_reimagined");

   private WingCombatSignal() {
   }

   static float strength(LivingEntity var0, float var1) {
      float var2 = Math.max(var0.swinging ? 0.65F : 0.0F, var0.getAttackAnim(var1));
      if (BETTER && WingCombatSignal.Better.localSwing(var0)) {
         var2 = Math.max(var2, 0.88F);
      }

      if (MOB) {
         Object var3 = var0 instanceof WalkerPlayerView ? var0.level().getEntity(var0.getId()) : var0;
         if (WingCombatSignal.Mob.swing((Entity)var3)) {
            var2 = Math.max(var2, 0.9F);
         }
      }

      return var2;
   }

   private static final class Better {
      static boolean localSwing(LivingEntity var0) {
         Minecraft var1 = Minecraft.getInstance();
         if (var0 == var1.player && var1 instanceof MinecraftClient_BetterCombat var2 && (var2.getUpswingTicks() > 0 || var2.isWeaponSwingInProgress())) {
            return true;
         }

         return false;
      }
   }

   private static final class Mob {
      static boolean swing(Entity var0) {
         if (var0 instanceof MobCombatState var1 && (var1.bmc$getPendingAttack() != null || var1.bmc$getWindupTicks() > 0)) {
            return true;
         }

         return false;
      }
   }
}
