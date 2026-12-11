package dev.realwalkers;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent.Pre;
import org.slf4j.Logger;

final class Battle {
   private static final Logger LOG = LogUtils.getLogger();
   private static final Map<ServerLevel, Battle> RUNS = new WeakHashMap<>();
   private static final String[] SPECIAL = new String[]{
      "rapier", "greathammer", "glaive", "katana", "scythe", "greataxe", "claymore", "sai", "chakram", "twinblade", "longsword", "cutlass", "spear", "halberd"
   };
   private static final EquipmentSlot[] SLOTS = new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
   private static final Item[][] ARMOR = new Item[][]{
      {Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE, Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS},
      {Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE, Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS},
      {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS},
      {Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS},
      {Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS},
      {Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS}
   };
   private final Map<UUID, Battle.Soldier> soldiers = new LinkedHashMap<>();
   private final Map<Long, ArrayList<Battle.Soldier>> grid = new HashMap<>();
   private final int[] living = new int[2];
   private final int count;
   private final BlockPos center;
   private int seeded;
   private int hits;
   private int deaths;
   private long started = -1L;
   private boolean finished;

   private Battle(int var1, BlockPos var2) {
      this.count = var1;
      this.center = var2;
   }

   static void register(RegisterCommandsEvent var0) {
      var0.getDispatcher()
         .register(
            (LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal("walkerbattle")
                     .requires(var0x -> var0x.hasPermission(2)))
                  .then(
                     Commands.literal("begin")
                        .then(
                           Commands.argument("perSide", IntegerArgumentType.integer(1, 1000))
                              .then(Commands.argument("center", BlockPosArgument.blockPos()).executes(var0x -> {
                                 CommandSourceStack var1 = (CommandSourceStack)var0x.getSource();
                                 ServerLevel var2 = var1.getLevel();
                                 if (!RUNS.containsKey(var2) && Duel.initialize()) {
                                    BlockPos var3 = BlockPosArgument.getLoadedBlockPos(var0x, "center");
                                    int var4 = IntegerArgumentType.getInteger(var0x, "perSide");
                                    Battle var5 = new Battle(var4, var3);
                                    if (!var5.check(var2)) {
                                       var1.sendFailure(Component.literal("Arena needs a flat, loaded field and two unobstructed blocks above it."));
                                       return 0;
                                    } else {
                                       RUNS.put(var2, var5);
                                       var1.sendSuccess(() -> Component.literal("Staging " + 2 * var4 + " real Walkers."), false);
                                       return 1;
                                    }
                                 } else {
                                    var1.sendFailure(Component.literal("Existing battle, or Better Combat + Better Mob Combat not available."));
                                    return 0;
                                 }
                              }))
                        )
                  ))
               .then(Commands.literal("status").executes(var0x -> {
                  CommandSourceStack var1 = (CommandSourceStack)var0x.getSource();
                  Battle var2 = RUNS.get(var1.getLevel());
                  var1.sendSuccess(() -> Component.literal(var2 == null ? "No battle" : var2.status()), false);
                  return 1;
               }))
         );
   }

   private BlockPos slot(int var1, int var2) {
      int var3 = var1 % 25;
      int var4 = var1 / 25;
      return this.center.offset((var2 == 0 ? -1 : 1) * (5 + var4 * 2), 0, (var3 - 12) * 2);
   }

   private boolean check(ServerLevel var1) {
      for (int var2 = this.slot(this.count - 1, 0).getX() - 2; var2 <= this.slot(this.count - 1, 1).getX() + 2; var2++) {
         for (int var3 = this.center.getZ() - 26; var3 <= this.center.getZ() + 26; var3++) {
            BlockPos var4 = new BlockPos(var2, this.center.getY(), var3);
            if (!var1.hasChunkAt(var4)
               || !var1.getBlockState(var4.below()).isFaceSturdy(var1, var4.below(), Direction.UP)
               || !var1.getBlockState(var4).getCollisionShape(var1, var4).isEmpty()
               || !var1.getBlockState(var4.above()).getCollisionShape(var1, var4.above()).isEmpty()) {
               return false;
            }
         }
      }

      return true;
   }

   private Item armed(int var1) {
      int var2 = var1 % (SPECIAL.length + 7);
      if (var2 < SPECIAL.length) {
         Optional var3 = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse("simplyswords:diamond_" + SPECIAL[var2]));
         if (var3.isPresent()) {
            return (Item)var3.get();
         }
      }
      return switch (Math.floorMod(var2, 7)) {
         case 0 -> Items.IRON_AXE;
         case 1 -> Items.DIAMOND_AXE;
         case 2 -> Items.GOLDEN_SWORD;
         case 3 -> Items.NETHERITE_SWORD;
         case 4 -> Items.STONE_AXE;
         case 5 -> Items.IRON_SWORD;
         default -> Items.DIAMOND_SWORD;
      };
   }

   private boolean seed(ServerLevel var1, int var2) {
      int var3 = var2 % 2;
      int var4 = var2 / 2;
      BlockPos var5 = this.slot(var4, var3);
      Walker var6 = (Walker)Walkers.TYPE.get().create(var1);
      if (var6 == null) {
         return false;
      } else {
         var6.moveTo((double)var5.getX() + 0.5, (double)var5.getY(), (double)var5.getZ() + 0.5, var3 == 0 ? -90.0F : 90.0F, 0.0F);
         var6.setCustomName(Component.literal(var4 == 0 ? (var3 == 0 ? "A - Vanguard" : "B - Vanguard") : (var3 == 0 ? "A-" : "B-") + (var4 + 1)));
         var6.assignSocial(var3 == 0 ? "battle_a" : "battle_b", "steady");
         var6.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(this.armed(var4)));

         for (int var7 = 0; var7 < SLOTS.length; var7++) {
            var6.setItemSlot(SLOTS[var7], new ItemStack(ARMOR[(var4 * 17 + var7 * 7 + var4 / 11) % ARMOR.length][var7]));
         }

         for (EquipmentSlot var10 : EquipmentSlot.values()) {
            var6.setDropChance(var10, 0.0F);
         }

         if (!Duel.weaponEligible(var6)) {
            var6.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            if (!Duel.weaponEligible(var6)) {
               return false;
            }
         }

         var6.journeyCombatVisual(true);
         Battle.Soldier var12 = new Battle.Soldier(var6, var3);
         this.soldiers.put(var6.getUUID(), var12);
         if (!var1.addFreshEntity(var6)) {
            this.soldiers.remove(var6.getUUID());
            return false;
         } else {
            this.living[var3]++;
            return true;
         }
      }
   }

   static void tick(Pre var0) {
      if (var0.getLevel() instanceof ServerLevel var1) {
         Battle var5 = RUNS.get(var1);
         if (var5 != null && !var5.finished) {
            if (var5.seeded < var5.count * 2) {
               for (int var3 = 0; var3 < 80 && var5.seeded < var5.count * 2; var3++) {
                  if (!var5.seed(var1, var5.seeded)) {
                     var5.soldiers.values().forEach(var0x -> var0x.npc.discard());
                     RUNS.remove(var1);
                     LOG.error("[Nation Battle] STAGING FAILED at {}", var5.seeded);
                     return;
                  }

                  var5.seeded++;
               }

               if (var5.seeded == var5.count * 2) {
                  var5.started = var1.getGameTime() + 100L;
                  LOG.info(
                     "[Nation Battle] READY {}; weapons={}",
                     var5.status(),
                     var5.soldiers.values().stream().map(var0x -> var0x.npc.getMainHandItem().getItem()).distinct().count()
                  );
               }
            }

            long var6 = var1.getGameTime();
            if (var5.started >= 0L && var6 >= var5.started) {
               if (var6 == var5.started || var6 % 5L == 0L) {
                  var5.reindex();
               }

               if ((var6 - var5.started) % 200L == 0L) {
                  LOG.info("[Nation Battle] {}", var5.status());
               }
            }
         }
      }
   }

   private String status() {
      return "A=" + this.living[0] + " B=" + this.living[1] + " seeded=" + this.seeded + " hits=" + this.hits + " deaths=" + this.deaths;
   }

   private static int coord(double var0) {
      return (int)Math.floor(var0 / 8.0);
   }

   private static long key(int var0, int var1) {
      return (long)var0 << 32 | (long)var1 & 4294967295L;
   }

   private void reindex() {
      this.grid.clear();

      for (Battle.Soldier var2 : this.soldiers.values()) {
         if (!var2.dead && var2.npc.isAlive()) {
            this.grid.computeIfAbsent(key(coord(var2.npc.getX()), coord(var2.npc.getZ())), var0 -> new ArrayList<>()).add(var2);
         }
      }
   }

   private Battle.Soldier nearest(Battle.Soldier var1) {
      Walker var2 = var1.npc;
      int var3 = coord(var2.getX());
      int var4 = coord(var2.getZ());
      Battle.Soldier var5 = null;
      double var6 = Double.MAX_VALUE;

      for (int var8 = -2; var8 <= 2; var8++) {
         for (int var9 = -2; var9 <= 2; var9++) {
            ArrayList<Battle.Soldier> var10 = this.grid.get(key(var3 + var8, var4 + var9));
            if (var10 != null) {
               for (Battle.Soldier var12 : var10) {
                  if (var12.team != var1.team && !var12.dead && var12.npc.isAlive()) {
                     double var13 = var2.distanceToSqr(var12.npc);
                     if (var13 < var6) {
                        var6 = var13;
                        var5 = var12;
                     }
                  }
               }
            }
         }
      }

      if (var5 == null) {
         for (Battle.Soldier var16 : this.soldiers.values()) {
            if (var16.team != var1.team && !var16.dead && var16.npc.isAlive()) {
               double var17 = var2.distanceToSqr(var16.npc);
               if (var17 < var6) {
                  var6 = var17;
                  var5 = var16;
               }
            }
         }
      }

      return var5;
   }

   static boolean step(Walker var0, ServerLevel var1) {
      Battle var2 = RUNS.get(var1);
      if (var2 == null) {
         return false;
      } else {
         Battle.Soldier var3 = var2.soldiers.get(var0.getUUID());
         if (var3 == null) {
            return false;
         } else {
            long var4 = var1.getGameTime();
            if (!var2.finished && !var3.dead && var2.started >= 0L && var4 >= var2.started) {
               if (var3.foe == null || var3.foe.dead || !var3.foe.npc.isAlive() || var4 >= var3.next) {
                  if (var3.attack == null || var3.foe == null || var3.foe.dead) {
                     var3.foe = var2.nearest(var3);
                  }

                  var3.next = var4 + 15L + (long)Math.floorMod(var0.getId(), 11);
               }

               if (var3.foe == null) {
                  return true;
               } else {
                  Walker var6 = var3.foe.npc;
                  if (var0.getTarget() != var6) {
                     var0.setTarget(var6);
                  }

                  var3.attack = Duel.battlePending(var0);
                  boolean var7 = var0.aimForNativeAttack(var6);
                  if (var3.attack != null) {
                     var0.getMoveControl().setWantedPosition(var0.getX(), var0.getY(), var0.getZ(), 0.0);
                  } else if (var7 && Duel.inRange(var0, var6) && Duel.canContact(var0, var6)) {
                     var0.getMoveControl().setWantedPosition(var0.getX(), var0.getY(), var0.getZ(), 0.0);
                     Duel.requestAttack(var0, var6);
                     var3.attack = Duel.battlePending(var0);
                  } else {
                     var0.getMoveControl().setWantedPosition(var6.getX(), var6.getY(), var6.getZ(), 1.05);
                  }

                  return true;
               }
            } else {
               return true;
            }
         }
      }
   }

   static void damage(LivingIncomingDamageEvent var0) {
      if (var0.getEntity().level() instanceof ServerLevel var1) {
         Battle var6 = RUNS.get(var1);
         if (var6 != null) {
            Battle.Soldier var3 = var6.soldiers.get(var0.getEntity().getUUID());
            Entity var4 = var0.getSource().getEntity();
            Battle.Soldier var5 = var4 == null ? null : var6.soldiers.get(var4.getUUID());
            if (var5 != null || var3 != null) {
               if (var5 != null && var3 != null && var5.team != var3.team && !var6.finished && var0.getSource().is(DamageTypes.MOB_ATTACK)) {
                  var6.hits++;
               } else {
                  var0.setCanceled(true);
               }
            }
         }
      }
   }

   static void death(LivingDeathEvent var0) {
      if (var0.getEntity().level() instanceof ServerLevel var1) {
         Battle var7 = RUNS.get(var1);
         if (var7 != null && !var7.finished) {
            Battle.Soldier var3 = var7.soldiers.get(var0.getEntity().getUUID());
            if (var3 != null && !var3.dead) {
               var3.dead = true;
               var7.deaths++;
               var7.living[var3.team]--;
               if (var7.living[var3.team] == 0) {
                  var7.finished = true;
                  String var4 = (var3.team == 1 ? "A" : "B") + " wins; " + var7.status() + ", ticks=" + (var1.getGameTime() - var7.started);
                  LOG.info("[Nation Battle] VICTORY {}", var4);
                  var1.players().forEach(var1x -> var1x.sendSystemMessage(Component.literal(var4)));

                  for (Battle.Soldier var6 : var7.soldiers.values()) {
                     if (!var6.dead) {
                        var6.npc.setTarget(null);
                        var6.npc.getMoveControl().setWantedPosition(var6.npc.getX(), var6.npc.getY(), var6.npc.getZ(), 0.0);
                        var6.npc.journeyCombatVisual(false);
                     }
                  }
               }
            }
         }
      }
   }

   private static final class Soldier {
      final Walker npc;
      final int team;
      Battle.Soldier foe;
      Object attack;
      boolean dead;
      long next;

      Soldier(Walker var1, int var2) {
         this.npc = var1;
         this.team = var2;
      }
   }
}
