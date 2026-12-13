package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.lang.reflect.Method;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.slf4j.Logger;

final class Duel {
   static final boolean ENABLED = Boolean.getBoolean("realwalkers.enableDuel");
   private static final String BMC = "better_mob_combat_reimagined";
   private static final String BC = "bettercombat";
   static final int COUNTDOWN = 140;
   private static Method eligible;
   private static Method pending;
   private static Method withinRange;
   private static Method begin;
   private static Method startDelay;
   private static Method select;
   private static Method combo;
   private static Method rawAttack;
   private static Method attackRange;
   private static Method intersects;
   private static boolean attempted;
   private static final Logger LOG = LogUtils.getLogger();

   static boolean initialize() {
      if (attempted) {
         return eligible != null && pending != null && withinRange != null && begin != null;
      } else {
         attempted = true;
         if (ModList.get().isLoaded("better_mob_combat_reimagined") && ModList.get().isLoaded("bettercombat")) {
            try {
               ClassLoader var0 = Duel.class.getClassLoader();
               Class var1 = Class.forName("bmc_re.better_mob_combat.logic.MobCombatLogic", false, var0);
               eligible = var1.getMethod("isEligible", Mob.class);
               withinRange = var1.getMethod("isWithinWeaponRange", Mob.class, LivingEntity.class);
               begin = var1.getMethod("beginAttack", Mob.class, Entity.class);
               Class var2 = Class.forName("bmc_re.better_mob_combat.api.MobCombatState", false, var0);
               pending = var2.getMethod("bmc$getPendingAttack");
               startDelay = var2.getMethod("bmc$getAttackStartDelayTicks");
               combo = var2.getMethod("bmc$getComboCount");
               Class var3 = Class.forName("bmc_re.better_mob_combat.logic.MobAttackSelector", false, var0);
               select = var3.getMethod("select", LivingEntity.class, int.class);
               Class var4 = select.getReturnType();
               rawAttack = var4.getMethod("attack");
               attackRange = Class.forName("bmc_re.better_mob_combat.logic.MobCombatMath", false, var0).getMethod("attackRange", Mob.class, var4);
               intersects = Class.forName("bmc_re.better_mob_combat.logic.MobAttackCollision", false, var0)
                  .getMethod("intersects", Mob.class, Entity.class, rawAttack.getReturnType(), double.class);
            } catch (LinkageError | ReflectiveOperationException var5) {
               LOG.warn("[Real Walkers Duel] Native combat API unavailable", var5);
            }

            return eligible != null && pending != null && withinRange != null && begin != null;
         } else {
            return false;
         }
      }
   }

   static String create(CommandSourceStack var0, BlockPos var1, BlockPos var2) {
      return create(var0, var1, var2, Items.DIAMOND_SWORD, "Diamond Sword", Items.DIAMOND_AXE, "Diamond Axe");
   }

   static String createBasic(CommandSourceStack source, BlockPos first, BlockPos second) {
      return create(source, first, second, Items.WOODEN_SWORD, "Wooden Sword",
         Items.STONE_AXE, "Stone Axe", true);
   }

   static String createSimply(CommandSourceStack var0, BlockPos var1, BlockPos var2) {
      Optional var3 = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("simplyswords:diamond_rapier"));
      Optional var4 = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("simplyswords:diamond_greathammer"));
      return !var3.isEmpty() && !var4.isEmpty()
         ? create(var0, var1, var2, (Item)var3.get(), "Diamond Rapier", (Item)var4.get(), "Diamond Greathammer")
         : "Official Simply Swords diamond rapier and greathammer are not registered. No duel started.";
   }

   private static String create(CommandSourceStack var0, BlockPos var1, BlockPos var2, Item var3, String var4, Item var5, String var6) {
      return create(var0, var1, var2, var3, var4, var5, var6, false);
   }

   private static String create(CommandSourceStack var0, BlockPos var1, BlockPos var2, Item var3, String var4, Item var5, String var6, boolean basic) {
      if (ENABLED && initialize()) {
         if (!(var1.distSqr(var2) < 2.25) && !(var1.distSqr(var2) > 144.0)) {
            ServerLevel var7 = var0.getLevel();
            Walker var8 = make(var7, var1, var3, var4, basic);
            Walker var9 = make(var7, var2, var5, var6, basic);
            if (var8 != null && var9 != null) {
               try {
                  if (!(Boolean)eligible.invoke(null, var8) || !(Boolean)eligible.invoke(null, var9)) {
                     return "The native adapter does not recognize both armed walkers. No duel started.";
                  }
               } catch (RuntimeException | ReflectiveOperationException var12) {
                  return "The native adapter could not verify both weapons. No duel started.";
               }

               long var10 = var7.getGameTime();
               var8.prepareDuel(var9.getUUID(), var10);
               var9.prepareDuel(var8.getUUID(), var10);
               if (!var7.addFreshEntity(var8)) {
                  return "Could not spawn the sword walker.";
               } else if (!var7.addFreshEntity(var9)) {
                  var8.discard();
                  return "Could not spawn the axe walker.";
               } else {
                  var8.setYRot(var8.getYRot() - 90.0F);
                  var9.setYRot(var9.getYRot() + 90.0F);
                  LOG.info("[Real Walkers Duel] COUNTDOWN {}={} {}={}", new Object[]{var4, var8.getUUID(), var6, var9.getUUID()});
                  return "Duel starts in 7 seconds: " + (basic ? "basic loadout, " : "full diamond armour, ") + var4 + " vs " + var6 + ".";
               }
            } else {
               return "Both positions need solid floor and two clear blocks.";
            }
         } else {
            return "Use distinct arena positions 2 to 12 blocks apart.";
         }
      } else {
         return "Duel requires the opt-in JVM flag and installed Better Combat + Better Mob Combat.";
      }
   }

   private static Walker make(ServerLevel var0, BlockPos var1, Item var2, String var3, boolean basic) {
      Walker var4 = (Walker)Walkers.TYPE.get().create(var0);
      if (var4 != null && var0.getWorldBorder().isWithinBounds(var1) && !var0.getBlockState(var1.below()).getCollisionShape(var0, var1.below()).isEmpty()) {
         var4.moveTo((double)var1.getX() + 0.5, (double)var1.getY(), (double)var1.getZ() + 0.5, 0.0F, 0.0F);
         if (!var0.noCollision(var4, var4.getBoundingBox())) {
            return null;
         } else {
            var4.setCustomName(Component.literal(var3));
            if (basic) {
               var4.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
               var4.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
            } else {
               var4.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
               var4.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
               var4.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
               var4.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));
            }
            var4.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(var2));

            for (EquipmentSlot var8 : EquipmentSlot.values()) {
               if (!var4.getItemBySlot(var8).isEmpty()) {
                  var4.setDropChance(var8, 0.0F);
               }
            }

            return var4;
         }
      } else {
         return null;
      }
   }

   static boolean weaponEligible(Walker var0) {
      if (!initialize()) {
         return false;
      } else {
         try {
            return (Boolean)eligible.invoke(null, var0) && select.invoke(null, var0, 0) != null;
         } catch (RuntimeException | ReflectiveOperationException var2) {
            return false;
         }
      }
   }

   static Object battlePending(Walker var0) {
      try {
         return pending.invoke(var0);
      } catch (RuntimeException | ReflectiveOperationException var2) {
         return null;
      }
   }

   static boolean inRange(Walker var0, LivingEntity var1) {
      if (withinRange == null) {
         return false;
      } else {
         try {
            return (Boolean)withinRange.invoke(null, var0, var1);
         } catch (RuntimeException | ReflectiveOperationException var3) {
            return false;
         }
      }
   }

   static boolean canContact(Walker var0, LivingEntity var1) {
      if (intersects == null) {
         return true;
      } else {
         try {
            Object var2 = select.invoke(null, var0, (Integer)combo.invoke(var0));
            if (var2 == null) {
               return false;
            } else {
               Object var3 = rawAttack.invoke(var2);
               double var4 = (Double)attackRange.invoke(null, var0, var2);
               return (Boolean)intersects.invoke(null, var0, var1, var3, var4);
            }
         } catch (RuntimeException | ReflectiveOperationException var6) {
            return false;
         }
      }
   }

   static boolean windingUp(Walker var0) {
      if (startDelay == null) {
         return false;
      } else {
         try {
            return (Integer)startDelay.invoke(var0) > 0;
         } catch (RuntimeException | ReflectiveOperationException var2) {
            return false;
         }
      }
   }

   static boolean usesRapier(Walker var0) {
      ResourceLocation var1 = BuiltInRegistries.ITEM.getKey(var0.getMainHandItem().getItem());
      return var1.getNamespace().equals("simplyswords") && var1.getPath().endsWith("_rapier");
   }

   static void requestAttack(Walker var0, LivingEntity var1) {
      if (begin != null) {
         try {
            begin.invoke(null, var0, var1);
         } catch (RuntimeException | ReflectiveOperationException var3) {
         }
      }
   }

   static Object nativePending(Walker var0, Object var1) {
      if (pending == null) {
         return null;
      } else {
         try {
            Object var2 = pending.invoke(var0);
            if (var2 != null && var2 != var1) {
               Object var3 = var2.getClass().getMethod("attack").invoke(var2);
               Object var4 = var3.getClass().getMethod("animation").invoke(var3);
               LOG.info(
                  "[Real Walkers Duel] NATIVE_ATTACK {} weapon={} animation={} distance={}",
                  new Object[]{var0.getUUID(), var0.getMainHandItem(), var4, var0.getTarget() == null ? -1.0 : (double)var0.distanceTo(var0.getTarget())}
               );
            }

            return var2;
         } catch (ReflectiveOperationException var5) {
            return null;
         }
      }
   }

   static void guard(LivingIncomingDamageEvent var0) {
      if (var0.getSource().getEntity() instanceof Walker var1 && var1.isDuelParticipant()) {
         if (!(var0.getEntity() instanceof Walker var6) || !var1.isDuelWith(var6.getUUID())) {
            var0.setCanceled(true);
            return;
         }

         LOG.info(
            "[Real Walkers Duel] HIT attacker={} target={} incoming={} hpBefore={}",
            new Object[]{var1.getUUID(), var6.getUUID(), var0.getAmount(), var6.getHealth()}
         );
         return;
      }

      if (var0.getEntity() instanceof Walker var2 && var2.isDuelParticipant()) {
         var0.setCanceled(true);
      }
   }

   static void death(LivingDeathEvent var0) {
      if (var0.getEntity() instanceof Walker var1 && var0.getSource().getEntity() instanceof Walker var2 && var2.isDuelWith(var1.getUUID())) {
         LOG.info(
            "[Real Walkers Duel] WINNER {} ({}, health={}); defeated {} ({})",
            new Object[]{var2.getUUID(), var2.getName().getString(), var2.getHealth(), var1.getUUID(), var1.getName().getString()}
         );
         var2.level()
            .players()
            .forEach(var1x -> var1x.sendSystemMessage(Component.literal(var2.getName().getString() + " won the duel. Health: " + var2.getHealth())));
         var1.finishDuel();
         var2.finishDuel();
      }
   }

   private Duel() {
   }
}
