package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedData.Factory;

public final class ActorStage extends SavedData {
   private static final int MAX = 4096;
   private static final int STRIDE = 8;
   public static final int WANDERER_PALETTE = 16;
   private static final Factory<ActorStage> FACTORY = new Factory<>(ActorStage::new, ActorStage::load);
   private List<ActorStage.Cast> cast = List.of();
   private List<ActorStage.Link> links = List.of();
   private Map<ChunkPos, ActorStage.Role> roles = Map.of();

   public static ActorStage get(ServerLevel var0) {
      return (ActorStage)var0.getDataStorage().computeIfAbsent(FACTORY, "realwalkers_actor_stage");
   }

   public List<ActorStage.Cast> actors() {
      return this.cast;
   }

   public List<ActorStage.Link> links() {
      return this.links;
   }

   long roadActors() {
      return this.cast.stream().filter(var0 -> var0.palette == 16).count();
   }

   boolean isPublicRoad(ChunkPos var1, SettlementMap var2) {
      SettlementMap.Road var3 = var2.road("starter_lane");
      return var3 != null && var3.chunks().contains(var1) && var2.settlementAt(var1).isEmpty();
   }

   Optional<ActorStage.Role> role(ChunkPos var1) {
      return Optional.ofNullable(this.roles.get(var1));
   }

   static void prepare(ServerLevel var0, SettlementMap var1) {
      ActorStage var2 = get(var0);
      if (var2.cast.isEmpty()) {
         ArrayList var3 = new ArrayList();
         LinkedHashMap<ChunkPos, ActorStage.Role> var4 = new LinkedHashMap<>();
         ArrayList<Set<ChunkPos>> var5 = new ArrayList<>();
         Comparator<ChunkPos> var6 = Comparator.<ChunkPos>comparingInt(var0x -> var0x.z).thenComparingInt(var0x -> var0x.x);
         ActorStage.Role[] var7 = new ActorStage.Role[]{
            ActorStage.Role.RESIDENTIAL,
            ActorStage.Role.FARM,
            ActorStage.Role.MARKET,
            ActorStage.Role.WORKSHOP,
            ActorStage.Role.SQUARE,
            ActorStage.Role.KITCHEN,
            ActorStage.Role.FARM,
            ActorStage.Role.RESIDENTIAL,
            ActorStage.Role.ROADSIDE
         };

         for (String var9 : ConcreteTerritories.IDS) {
            List var10 = var1.town(var9).stream().sorted(var6).toList();
            HashSet var11 = new HashSet(var10);
            var5.add(var11);

            for (int var12 = 0; var12 < var10.size(); var12++) {
               var4.put((ChunkPos)var10.get(var12), var7[var12 % var7.length]);
            }
         }

         LinkedHashSet<ChunkPos> var28 = new LinkedHashSet<>(var4.keySet());
         SettlementMap.Road var29 = var1.road("starter_lane");
         if (var29 != null) {
            var28.addAll(var29.chunks());
         }

         ArrayList<ActorStage.Link> var30 = new ArrayList<>();
         Set<ChunkPos> var31 = var29 == null ? Set.of() : new HashSet<>(var29.chunks());

         for (ChunkPos var13 : var28) {
            for (ChunkPos var15 : List.of(new ChunkPos(var13.x + 1, var13.z), new ChunkPos(var13.x, var13.z + 1))) {
               if (var28.contains(var15)
                  && (var31.contains(var13) && var31.contains(var15) || var5.stream().anyMatch(var2x -> var2x.contains(var13) && var2x.contains(var15)))) {
                  var30.add(new ActorStage.Link(var13.x, var13.z, var15.x, var15.z));
               }
            }
         }

         for (int var33 = 0; var33 < ConcreteTerritories.IDS.size(); var33++) {
            List var35 = var1.town(ConcreteTerritories.IDS.get(var33)).stream().sorted(var6).toList();

            for (int var37 = 0; var37 < var35.size(); var37++) {
               ChunkPos var39 = (ChunkPos)var35.get(var37);
               ActorStage.Role var16 = (ActorStage.Role)var4.get(var39);
               putResources(var0, var39, var16);
               Random var17 = new Random(var0.getSeed() ^ ChunkPos.asLong(var39.x, var39.z) * -7046029254386353131L);
               ArrayList var18 = new ArrayList();

               for (int var22 : new int[]{1, 3, 5, 9, 12, 14}) {
                  for (int var26 : new int[]{1, 3, 5, 9, 12, 14}) {
                     BlockPos var27 = site(var0, var39.getMinBlockX() + var26, var39.getMinBlockZ() + var22);
                     if (var27 != null) {
                        var18.add(var27);
                     }
                  }
               }

               Collections.shuffle(var18, var17);
               int var44 = Math.min(var18.size(), 21 + (var37 % 3 == 0 ? 1 : 0));

               for (int var46 = 0; var46 < var44; var46++) {
                  BlockPos var48 = (BlockPos)var18.get(var46);
                  int var50 = var48.getX();
                  int var51 = var48.getZ();
                  if (var46 % 5 != 0) {
                     int var52 = var48.getX() + (var46 % 2 == 0 ? 2 : -2);
                     int var54 = var48.getZ() + (var46 % 3 == 0 ? 2 : 0);
                     if (permitted(var39, var52, var54) && clearSegment(var0, var48, var52, var54)) {
                        var50 = var52;
                        var51 = var54;
                     }
                  }

                  int var53 = var16.ordinal() << 8 | var17.nextInt(256);
                  var3.add(new ActorStage.Cast(var3.size() + 1, var48.getX(), var48.getY(), var48.getZ(), var50, var51, var53, var33));
               }
            }
         }

         for (ActorStage.Link var36 : var30) {
            if (var3.size() >= 4096) {
               break;
            }

            ChunkPos var38 = new ChunkPos(var36.ax, var36.az);
            if (Math.floorMod(var38.x * 31 + var38.z, 9) == 0) {
               int var40 = var38.getMiddleBlockX();
               int var41 = var38.getMiddleBlockZ();
               int var42 = var40;
               int var43 = var41;
               if (var36.ax != var36.bx) {
                  var40 = var38.getMaxBlockX() - 1;
                  var42 = var40 + 4;
               } else {
                  var41 = var38.getMaxBlockZ() - 1;
                  var43 = var41 + 4;
               }

               BlockPos var45 = site(var0, var40, var41);
               if (var45 != null && clearSegment(var0, var45, var42, var43)) {
                  String var47 = var1.settlementAt(var38).orElse("");
                  int var49 = ConcreteTerritories.IDS.indexOf(var47);
                  if (var49 >= 0) {
                     var3.add(
                        new ActorStage.Cast(
                           var3.size() + 1,
                           var40,
                           var45.getY(),
                           var41,
                           var42,
                           var43,
                           ActorStage.Role.ROADSIDE.ordinal() << 8 | Math.floorMod(var40 + var41, 256),
                           var49
                        )
                     );
                  }
               }
            }
         }

         addPublicTravelers(var0, var1, var3);
         var2.cast = List.copyOf(var3);
         var2.links = List.copyOf(var30);
         var2.roles = Map.copyOf(var4);
         var2.setDirty();
         LogUtils.getLogger()
            .info(
               "[Civilization Actors] Prepared {} persistent actors, {} functional chunks and {} shared-edge connections before player login.",
               new Object[]{var2.cast.size(), var2.roles.size(), var2.links.size()}
            );
      }
   }

   private static void addPublicTravelers(ServerLevel var0, SettlementMap var1, List<ActorStage.Cast> var2) {
      List var3 = var1.nodes("starter_lane");
      if (!var3.isEmpty()) {
         int var4 = var2.size();

         for (int var5 = 1; var5 < var3.size(); var5++) {
            BlockPos var6 = (BlockPos)var3.get(var5 - 1);
            BlockPos var7 = (BlockPos)var3.get(var5);
            int var8 = var7.getX() - var6.getX();
            int var9 = var7.getZ() - var6.getZ();
            if (var6.getY() == var7.getY() && var8 == 0 != (var9 == 0)) {
               int var10 = Integer.signum(var8);
               int var11 = Integer.signum(var9);

               for (int var15 : new int[]{-1, 0, 1}) {
                  int var16 = var6.getX() + var11 * var15;
                  int var17 = var6.getZ() - var10 * var15;
                  int var18 = var7.getX() + var11 * var15;
                  int var19 = var7.getZ() - var10 * var15;
                  if (!var1.settlementAt(new ChunkPos(new BlockPos(var16, var6.getY(), var17))).isPresent()
                     && !var1.settlementAt(new ChunkPos(new BlockPos(var18, var7.getY(), var19))).isPresent()) {
                     BlockPos var20 = site(var0, var16, var17);
                     BlockPos var21 = site(var0, var18, var19);
                     if (var20 != null
                        && var21 != null
                        && var0.getBlockState(var20.below()).is(Blocks.GRAVEL)
                        && var0.getBlockState(var21.below()).is(Blocks.GRAVEL)
                        && clearSegment(var0, var20, var18, var19)) {
                        int var22 = Math.floorMod(var5 * 37 + var15 * 51, 256);
                        var2.add(
                           new ActorStage.Cast(var2.size() + 1, var16, var20.getY(), var17, var18, var19, ActorStage.Role.ROADSIDE.ordinal() << 8 | var22, 16)
                        );
                        if (var2.size() - var4 >= 16) {
                           return;
                        }
                     }
                  }
               }
            }
         }

         LogUtils.getLogger().info("[Civilization Actors] Prepared {} Wanderer pedestrians on public roads.", var2.size() - var4);
      }
   }

   private static boolean permitted(ChunkPos var0, int var1, int var2) {
      return var1 > var0.getMinBlockX()
         && var1 < var0.getMaxBlockX()
         && var2 > var0.getMinBlockZ()
         && var2 < var0.getMaxBlockZ()
         && var1 != var0.getMiddleBlockX()
         && var2 != var0.getMiddleBlockZ();
   }

   private static BlockPos site(ServerLevel var0, int var1, int var2) {
      int var3 = var0.getHeight(Types.WORLD_SURFACE, var1, var2);
      BlockPos var4 = new BlockPos(var1, var3, var2);
      if (var3 <= var0.getMinBuildHeight() || var3 >= var0.getMaxBuildHeight() - 2 || !var0.hasChunkAt(var4)) {
         return null;
      } else if (var0.getFluidState(var4.below()).isEmpty() && var0.isEmptyBlock(var4) && var0.isEmptyBlock(var4.above())) {
         BlockState var5 = var0.getBlockState(var4.below());
         return !var5.is(Blocks.GRAVEL) && !BuiltInRegistries.BLOCK.getKey(var5.getBlock()).getPath().endsWith("_concrete") ? null : var4;
      } else {
         return null;
      }
   }

   private static boolean clearSegment(ServerLevel var0, BlockPos var1, int var2, int var3) {
      for (int var4 = 1; var4 <= 4; var4++) {
         int var5 = var1.getX() + (int)Math.round((double)((var2 - var1.getX()) * var4) * 0.25);
         int var6 = var1.getZ() + (int)Math.round((double)((var3 - var1.getZ()) * var4) * 0.25);
         BlockPos var7 = site(var0, var5, var6);
         if (var7 == null || var7.getY() != var1.getY()) {
            return false;
         }
      }

      return true;
   }

   private static void putResources(ServerLevel var0, ChunkPos var1, ActorStage.Role var2) {
      Item var3 = switch (var2) {
         case FARM -> Items.WHEAT_SEEDS;
         case KITCHEN -> Items.BREAD;
         case MARKET -> Items.CARROT;
         case WORKSHOP -> Items.STICK;
         default -> null;
      };
      if (var3 != null) {
         BlockPos var4 = site(var0, var1.getMinBlockX() + 3, var1.getMinBlockZ() + 3);
         if (var4 != null && var0.setBlockAndUpdate(var4, Blocks.CHEST.defaultBlockState())) {
            if (var0.getBlockEntity(var4) instanceof ChestBlockEntity var5) {
               var5.setItem(0, new ItemStack(var3, var2 == ActorStage.Role.KITCHEN ? 8 : 6));
               if (var2 == ActorStage.Role.FARM) {
                  var5.setItem(1, new ItemStack(Items.POTATO, 4));
               }

               var5.setChanged();
            }
         }
      }
   }

   public CompoundTag save(CompoundTag var1, Provider var2) {
      int[] var3 = new int[this.cast.size() * 8];
      int var4 = 0;

      for (ActorStage.Cast var6 : this.cast) {
         var3[var4++] = var6.id;
         var3[var4++] = var6.x;
         var3[var4++] = var6.y;
         var3[var4++] = var6.z;
         var3[var4++] = var6.endX;
         var3[var4++] = var6.endZ;
         var3[var4++] = var6.phase;
         var3[var4++] = var6.palette;
      }

      var1.putIntArray("Cast", var3);
      int[] var23 = new int[this.links.size() * 4];
      var4 = 0;

      for (ActorStage.Link var7 : this.links) {
         var23[var4++] = var7.ax;
         var23[var4++] = var7.az;
         var23[var4++] = var7.bx;
         var23[var4++] = var7.bz;
      }

      var1.putIntArray("Links", var23);
      int[] var25 = new int[this.roles.size() * 3];
      var4 = 0;

      for (Entry var8 : this.roles.entrySet()) {
         var25[var4++] = ((ChunkPos)var8.getKey()).x;
         var25[var4++] = ((ChunkPos)var8.getKey()).z;
         var25[var4++] = ((ActorStage.Role)var8.getValue()).ordinal();
      }

      var1.putIntArray("Roles", var25);
      return var1;
   }

   private static ActorStage load(CompoundTag var0, Provider var1) {
      ActorStage var2 = new ActorStage();
      int[] var3 = var0.getIntArray("Cast");
      ArrayList var4 = new ArrayList();

      for (byte var5 = 0; var5 + 7 < var3.length && var4.size() < 4096; var5 += 8) {
         if (var3[var5] > 0
            && var3[var5 + 7] >= 0
            && var3[var5 + 7] <= 16
            && Math.abs((long)var3[var5 + 4] - (long)var3[var5 + 1]) <= 8L
            && Math.abs((long)var3[var5 + 5] - (long)var3[var5 + 3]) <= 8L) {
            var4.add(
               new ActorStage.Cast(var3[var5], var3[var5 + 1], var3[var5 + 2], var3[var5 + 3], var3[var5 + 4], var3[var5 + 5], var3[var5 + 6], var3[var5 + 7])
            );
         }
      }

      var2.cast = List.copyOf(var4);
      ArrayList var10 = new ArrayList();
      var3 = var0.getIntArray("Links");

      for (byte var6 = 0; var6 + 3 < var3.length && var10.size() < 2048; var6 += 4) {
         if (Math.abs((long)var3[var6] - (long)var3[var6 + 2]) + Math.abs((long)var3[var6 + 1] - (long)var3[var6 + 3]) == 1L) {
            var10.add(new ActorStage.Link(var3[var6], var3[var6 + 1], var3[var6 + 2], var3[var6 + 3]));
         }
      }

      var2.links = List.copyOf(var10);
      HashMap var11 = new HashMap();
      var3 = var0.getIntArray("Roles");

      for (byte var7 = 0; var7 + 2 < var3.length && var11.size() < 1024; var7 += 3) {
         if (var3[var7 + 2] >= 0 && var3[var7 + 2] < ActorStage.Role.values().length) {
            var11.put(new ChunkPos(var3[var7], var3[var7 + 1]), ActorStage.Role.values()[var3[var7 + 2]]);
         }
      }

      var2.roles = Map.copyOf(var11);
      return var2;
   }

   public static record Cast(int id, int x, int y, int z, int endX, int endZ, int phase, int palette) {
   }

   public static record Link(int ax, int az, int bx, int bz) {
   }

   static enum Role {
      RESIDENTIAL,
      FARM,
      KITCHEN,
      MARKET,
      WORKSHOP,
      SQUARE,
      ROADSIDE;
   }
}
