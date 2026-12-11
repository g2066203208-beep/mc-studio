package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap.Types;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent.PositionCheck.Result;
import net.neoforged.neoforge.event.level.LevelEvent.CreateSpawnPosition;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

final class StarterSettlements {
   private static final Set<ServerLevel> NEW = Collections.newSetFromMap(new WeakHashMap<>());
   private static final Direction[] CARDINAL = new Direction[]{Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH};

   static void noteNewWorld(CreateSpawnPosition var0) {
      if (var0.getLevel() instanceof ServerLevel var1 && var1.dimension() == Level.OVERWORLD) {
         NEW.add(var1);
      }
   }

   static void generate(ServerStartedEvent var0) {
      ServerLevel var1 = var0.getServer().overworld();
      if (NEW.remove(var1) && !Boolean.getBoolean("realwalkers.skipStarterSettlements")
         && !dev.realwalkers.worldgen.NationSurvey.ENABLED) {
         SettlementMap var2 = SettlementMap.get(var1);
         if (!var2.hasDefaultLayout()) {
            ChunkPos var3 = new ChunkPos(var1.getSharedSpawnPos());
            boolean var4 = Boolean.getBoolean("realwalkers.longJourneyDemo");
            Direction var5 = null;
            ChunkPos var6 = null;
            List<BlockPos> var7 = List.of();
            HashMap var8 = new HashMap();

            for (Direction var12 : CARDINAL) {
               ChunkPos var13 = new ChunkPos(var3.x + var12.getStepX() * (var4 ? 32 : 4), var3.z + var12.getStepZ() * (var4 ? 32 : 4));
               List<BlockPos> var14 = var4 ? longFlatRoute(var1, var3, var12, var8) : plan(var1, var3, var13, var12, var8);
               LogUtils.getLogger()
                  .info(
                     "[Real Walkers Settlements] Candidate {} -> {} start={} end={} {} columns.",
                     new Object[]{
                        var3,
                        var13,
                        var8.get(new StarterSettlements.Column(var3.getMiddleBlockX(), var3.getMiddleBlockZ())),
                        var8.get(new StarterSettlements.Column(var13.getMiddleBlockX(), var13.getMiddleBlockZ())),
                        var8.size()
                     }
                  );
               if (!var14.isEmpty()) {
                  var5 = var12;
                  var6 = var13;
                  var7 = var14;
                  break;
               }
            }

            if (var5 == null) {
               LogUtils.getLogger().warn("[Real Walkers Settlements] No safe corridor near world spawn; left world blocks/spawn untouched.");
            } else {
               List<BlockPos> route = var7;
               List<BlockPos> var17 = var4 ? IntStream.range(0, route.size()).filter(var0x -> var0x % 16 == 0).mapToObj(route::get).toList() : nodes(route);
               LinkedHashSet<BlockPos> var18 = new LinkedHashSet<>();

               for (BlockPos var21 : var7) {
                  for (int var23 = -1; var23 <= 1; var23++) {
                     for (int var27 = -1; var27 <= 1; var27++) {
                        BlockPos var15 = surface(var1, new StarterSettlements.Column(var21.getX() + var27, var21.getZ() + var23), var8);
                        if (var15 != null && Math.abs(var15.getY() - var21.getY()) <= 1) {
                           var18.add(var15.below());
                        }
                     }
                  }
               }

               var2.installDefaults(var3, var6, var17);
               BlockState var20 = Blocks.GRAVEL.defaultBlockState();
               ArrayList<BlockPos> var22 = new ArrayList<>();

               for (BlockPos var28 : var18) {
                  if (!var1.getBlockState(var28).is(Blocks.GRAVEL) && var1.setBlockAndUpdate(var28, var20)) {
                     var22.add(var28);
                  }
               }

               ConcreteTerritories.create(var1, var2, var3, var5, (BlockPos)var7.getFirst());

               for (BlockPos var29 : var22) {
                  if (var1.getBlockState(var29).is(Blocks.GRAVEL)) {
                     RoadFeedback.markAuthored(var1, var29, var20);
                  }
               }

               var1.setDefaultSpawnPos((BlockPos)var7.getFirst(), var5.toYRot());
               ActorStage.prepare(var1, var2);
               if (var4) {
                  for (int var26 = 0; var26 < 2; var26++) {
                     ArrayList<BlockPos> var30 = new ArrayList<>(var17);
                     if (var26 == 1) {
                        Collections.reverse(var30);
                        Direction var31 = var5.getClockWise();
                        var30.replaceAll(var1x -> var1x.relative(var31));
                     }

                     BlockPos var32 = (BlockPos)var30.getFirst();
                     Walker var16 = (Walker)Walkers.TYPE.get().create(var1);
                     if (var16 != null) {
                        var16.moveTo((double)var32.getX() + 0.5, (double)var32.getY(), (double)var32.getZ() + 0.5, var5.toYRot(), 0.0F);
                        var16.setCustomName(Component.literal(var26 == 0 ? "A - Lin" : "B - Tao"));
                        var16.setCustomNameVisible(true);
                        var16.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                        var16.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                        var16.addTag("public_journey");
                        var16.addTag(var26 == 0 ? "journey_a" : "journey_b");
                        var16.assignSocial(var26 == 0 ? "starter" : "wayfarer", "reserved");
                        var16.startJourney(var30);
                        if (var1.addFreshEntity(var16)) {
                           LogUtils.getLogger()
                              .info("[Public Journey] staged actor={} distance={} nodes={}", new Object[]{var16.getUUID(), var7.size() - 1, var17.size()});
                        }
                     }
                  }
               }

               LogUtils.getLogger()
                  .info(
                     "[Real Walkers Settlements] Start {} (9 chunks), destination {} (9 chunks), {} ordered nodes, {} road blocks prepared.",
                     new Object[]{var3, var6, var17.size(), var18.size()}
                  );
            }
         }
      }
   }

   static void safeSpawn(PositionCheck var0) {
      if (var0.getSpawnType() == MobSpawnType.NATURAL && var0.getEntity().getType().getCategory() == MobCategory.MONSTER) {
         ServerLevel var1 = var0.getLevel().getLevel();
         if (SettlementMap.isSheltered(var1, new ChunkPos(BlockPos.containing(var0.getX(), var0.getY(), var0.getZ())))) {
            var0.setResult(Result.FAIL);
         }
      }
   }

   private static List<BlockPos> longFlatRoute(ServerLevel var0, ChunkPos var1, Direction var2, Map<StarterSettlements.Column, Optional<BlockPos>> var3) {
      int var4 = var1.getMiddleBlockX();
      int var5 = var1.getMiddleBlockZ();
      ArrayList var6 = new ArrayList();
      int var7 = 0;

      for (int var8 = 0; var8 <= 512; var8++) {
         BlockPos var9 = surface(var0, new StarterSettlements.Column(var4 + var2.getStepX() * var8, var5 + var2.getStepZ() * var8), var3);
         if (var9 == null || var8 > 0 && var9.getY() != var7) {
            return List.of();
         }

         var7 = var9.getY();
         var6.add(var9);
      }

      return List.copyOf(var6);
   }

   private static List<BlockPos> plan(ServerLevel var0, ChunkPos var1, ChunkPos var2, Direction var3, Map<StarterSettlements.Column, Optional<BlockPos>> var4) {
      StarterSettlements.Column var5 = new StarterSettlements.Column(var1.getMiddleBlockX(), var1.getMiddleBlockZ());
      StarterSettlements.Column var6 = new StarterSettlements.Column(var2.getMiddleBlockX(), var2.getMiddleBlockZ());
      if (surface(var0, var5, var4) != null && surface(var0, var6, var4) != null) {
         HashMap var7 = new HashMap();
         HashMap<StarterSettlements.Column, Integer> var8 = new HashMap<>();
         PriorityQueue var9 = new PriorityQueue<>(Comparator.comparingInt(StarterSettlements.State::f).thenComparingInt(StarterSettlements.State::g));
         var8.put(var5, 0);
         var9.add(new StarterSettlements.State(var5, 0, var5.manhattan(var6) * 10));

         for (int var10 = 0; var10 < 1900 && !var9.isEmpty(); var10++) {
            StarterSettlements.State var11 = (StarterSettlements.State)var9.remove();
            StarterSettlements.Column var12 = var11.at;
            if (var11.g == var8.getOrDefault(var12, Integer.MAX_VALUE)) {
               if (var12.equals(var6)) {
                  ArrayList var23 = new ArrayList();

                  for (StarterSettlements.Column var24 = var12; var24 != null; var24 = (StarterSettlements.Column)var7.get(var24)) {
                     var23.add(surface(var0, var24, var4));
                  }

                  Collections.reverse(var23);
                  if (var23.size() <= 110 && nodes(var23).size() <= 96) {
                     return List.copyOf(var23);
                  }

                  return List.of();
               }

               BlockPos var13 = surface(var0, var12, var4);

               for (Direction var17 : CARDINAL) {
                  StarterSettlements.Column var18 = var12.move(var17);
                  int var19 = (var18.x - var5.x) * var3.getStepX() + (var18.z - var5.z) * var3.getStepZ();
                  int var20 = Math.abs((var18.x - var5.x) * var3.getStepZ() - (var18.z - var5.z) * var3.getStepX());
                  if (var19 >= -3 && var19 <= 67 && var20 <= 10) {
                     BlockPos var21 = surface(var0, var18, var4);
                     if (var21 != null && Math.abs(var13.getY() - var21.getY()) <= 1) {
                        int var22 = var11.g + 10 + Math.abs(var13.getY() - var21.getY()) * 4 + var20 / 3;
                        if (var22 < var8.getOrDefault(var18, Integer.MAX_VALUE)) {
                           var8.put(var18, var22);
                           var7.put(var18, var12);
                           var9.add(new StarterSettlements.State(var18, var22, var22 + var18.manhattan(var6) * 10));
                        }
                     }
                  }
               }
            }
         }

         return List.of();
      } else {
         return List.of();
      }
   }

   private static BlockPos surface(ServerLevel var0, StarterSettlements.Column var1, Map<StarterSettlements.Column, Optional<BlockPos>> var2) {
      return var2.computeIfAbsent(
            var1,
            var2x -> {
               var0.getChunk(var1.x >> 4, var1.z >> 4);
               BlockPos var3 = new BlockPos(var1.x, var0.getHeight(Types.WORLD_SURFACE, var1.x, var1.z), var1.z);
               if (var0.getWorldBorder().isWithinBounds(var3) && var3.getY() > var0.getMinBuildHeight() && var3.getY() < var0.getMaxBuildHeight() - 2) {
                  BlockState var4 = var0.getBlockState(var3.below());
                  if (!var4.is(Blocks.GRASS_BLOCK)
                     && !var4.is(Blocks.DIRT)
                     && !var4.is(Blocks.COARSE_DIRT)
                     && !var4.is(Blocks.PODZOL)
                     && !var4.is(Blocks.STONE)
                     && !var4.is(Blocks.SAND)
                     && !var4.is(Blocks.GRAVEL)
                     && !var4.is(Blocks.ROOTED_DIRT)) {
                     return Optional.empty();
                  } else {
                     return var0.isEmptyBlock(var3) && var0.isEmptyBlock(var3.above()) && var4.isFaceSturdy(var0, var3.below(), Direction.UP)
                        ? Optional.of(var3)
                        : Optional.empty();
                  }
               } else {
                  return Optional.empty();
               }
            }
         )
         .orElse(null);
   }

   private static List<BlockPos> nodes(List<BlockPos> var0) {
      ArrayList var1 = new ArrayList();
      var1.add((BlockPos)var0.getFirst());

      for (int var2 = 1; var2 < var0.size() - 1; var2++) {
         BlockPos var3 = (BlockPos)var0.get(var2 - 1);
         BlockPos var4 = (BlockPos)var0.get(var2);
         BlockPos var5 = (BlockPos)var0.get(var2 + 1);
         BlockPos var6 = var4.subtract(var3);
         BlockPos var7 = var5.subtract(var4);
         if (!var6.equals(var7) || var2 % 4 == 0) {
            var1.add(var4);
         }
      }

      var1.add((BlockPos)var0.getLast());
      return var1;
   }

   private static record Column(int x, int z) {
      StarterSettlements.Column move(Direction var1) {
         return new StarterSettlements.Column(this.x + var1.getStepX(), this.z + var1.getStepZ());
      }

      int manhattan(StarterSettlements.Column var1) {
         return Math.abs(this.x - var1.x) + Math.abs(this.z - var1.z);
      }
   }

   private static record State(StarterSettlements.Column at, int g, int f) {
   }
}
