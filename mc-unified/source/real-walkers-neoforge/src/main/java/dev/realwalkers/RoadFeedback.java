package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.HolderLookup.RegistryLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedData.Factory;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;

public final class RoadFeedback extends SavedData {
   private static final int MAX_CELLS = 32768;
   private static final Factory<RoadFeedback> FACTORY = new Factory<>(RoadFeedback::new, RoadFeedback::load);
   private static final Logger LOG = LogUtils.getLogger();
   private static final Direction[] SIDE = new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
   private final Map<Long, RoadFeedback.Road> roads = new HashMap<>();

   private static RoadFeedback of(ServerLevel var0) {
      return (RoadFeedback)var0.getDataStorage().computeIfAbsent(FACTORY, "realwalkers_road_feedback");
   }

   public static boolean markAuthored(ServerLevel var0, BlockPos var1, BlockState var2) {
      if (loaded(var0, var1) && validPosition(var0, var1) && material(var2) && var0.getBlockState(var1) == var2 && var2.isFaceSturdy(var0, var1, Direction.UP)) {
         RoadFeedback var3 = of(var0);
         RoadFeedback.Road var4 = var3.roads.get(var1.asLong());
         if (var4 != null) {
            return var4.intended == var2;
         } else if (var3.roads.size() >= 32768) {
            return false;
         } else {
            var3.roads.put(var1.asLong(), new RoadFeedback.Road(var2));
            var3.setDirty();
            return true;
         }
      } else {
         return false;
      }
   }

   public static RoadFeedback.Result arrived(ServerLevel var0, BlockPos var1, int var2) {
      if (var2 <= 0) {
         return RoadFeedback.Result.INVALID_ACTOR;
      } else if (!validPosition(var0, var1)) {
         return RoadFeedback.Result.UNAUTHORED;
      } else {
         return !loaded(var0, var1) ? RoadFeedback.Result.DEFERRED : of(var0).applyArrival(var0, var1, var2);
      }
   }

   private RoadFeedback.Result applyArrival(ServerLevel var1, BlockPos var2, int var3) {
      RoadFeedback.Road var4 = this.roads.get(var2.asLong());
      if (var4 == null) {
         return RoadFeedback.Result.UNAUTHORED;
      } else {
         BlockState var5 = var1.getBlockState(var2);
         boolean var6 = clearHeadroom(var1, var2);
         if (var5 == var4.intended && var6) {
            if (var4.demand.clear()) {
               this.setDirty();
            }

            return RoadFeedback.Result.INTACT;
         } else {
            long var7 = var1.getGameTime();
            if (var4.demand.prune(var7)) {
               this.setDirty();
            }

            long var9 = var4.demand.lastRequest(var3);
            boolean var11 = var4.demand.add(var3, var7);
            if (var9 != var4.demand.lastRequest(var3)) {
               this.setDirty();
            }

            if (!var4.demand.threshold()) {
               return var11 ? RoadFeedback.Result.RECORDED : RoadFeedback.Result.DUPLICATE;
            } else if (var5.is(Blocks.AIR) && var6) {
               if (!this.provablySafeHole(var1, var2, var4)) {
                  return RoadFeedback.Result.DEFERRED;
               } else if (var1.getBlockState(var2).is(Blocks.AIR) && var1.setBlock(var2, var4.intended, 18) && var1.getBlockState(var2) == var4.intended) {
                  var4.demand.clear();
                  var4.reportAt = -1L;
                  this.setDirty();
                  LOG.info("[Real Walkers Road] REPAIRED {} {} (three distinct arrival IDs)", var1.dimension().location(), var2);
                  return RoadFeedback.Result.REPAIRED;
               } else {
                  return RoadFeedback.Result.DEFERRED;
               }
            } else {
               return var11 ? this.obstruction(var1, var2, var4, var7) : RoadFeedback.Result.DUPLICATE;
            }
         }
      }
   }

   private RoadFeedback.Result obstruction(ServerLevel var1, BlockPos var2, RoadFeedback.Road var3, long var4) {
      if (var3.reportAt < 0L || var3.reportAt > var4 || var4 - var3.reportAt >= 1200L) {
         var3.reportAt = var4;
         this.setDirty();
         LOG.info("[Real Walkers Road] OBSTRUCTED {} {} (left unchanged)", var1.dimension().location(), var2);
      }

      return RoadFeedback.Result.OBSTRUCTED;
   }

   private boolean provablySafeHole(ServerLevel var1, BlockPos var2, RoadFeedback.Road var3) {
      BlockPos var4 = var2.below();
      if (var1.getBlockState(var4).isFaceSturdy(var1, var4, Direction.UP)
         && var1.getFluidState(var4).isEmpty()
         && var1.getFluidState(var2).isEmpty()
         && var3.intended.canSurvive(var1, var2)) {
         for (Direction var8 : SIDE) {
            BlockPos var9 = var2.relative(var8);
            if (!loaded(var1, var9) || !var1.getFluidState(var9).isEmpty() || !var1.getFluidState(var9.above()).isEmpty()) {
               return false;
            }
         }

         boolean var10 = this.continues(var1, var2, Direction.NORTH) && this.continues(var1, var2, Direction.SOUTH)
            || this.continues(var1, var2, Direction.EAST) && this.continues(var1, var2, Direction.WEST);
         if (!var10) {
            return false;
         } else {
            AABB var11 = new AABB(
               (double)var2.getX(), (double)var2.getY(), (double)var2.getZ(), (double)(var2.getX() + 1), (double)(var2.getY() + 3), (double)(var2.getZ() + 1)
            );
            return var1.getEntities((Entity)null, var11).isEmpty();
         }
      } else {
         return false;
      }
   }

   private boolean continues(ServerLevel var1, BlockPos var2, Direction var3) {
      BlockPos var4 = var2.relative(var3);
      RoadFeedback.Road var5 = this.roads.get(var4.asLong());
      return var5 != null && var1.getBlockState(var4) == var5.intended && clearHeadroom(var1, var4);
   }

   private static boolean clearHeadroom(ServerLevel var0, BlockPos var1) {
      return var0.getBlockState(var1.above()).isAir()
         && var0.getBlockState(var1.above(2)).isAir()
         && var0.getFluidState(var1.above()).isEmpty()
         && var0.getFluidState(var1.above(2)).isEmpty();
   }

   private static boolean material(BlockState var0) {
      return !var0.isAir() && !var0.hasBlockEntity() && var0.getFluidState().isEmpty();
   }

   private static boolean validPosition(ServerLevel var0, BlockPos var1) {
      return var1.getY() > var0.getMinBuildHeight() && var1.getY() < var0.getMaxBuildHeight() - 2 && var0.getWorldBorder().isWithinBounds(var1);
   }

   private static boolean loaded(ServerLevel var0, BlockPos var1) {
      return var0.getChunkSource().getChunkNow(var1.getX() >> 4, var1.getZ() >> 4) != null;
   }

   public CompoundTag save(CompoundTag var1, Provider var2) {
      ListTag var3 = new ListTag();

      for (Entry var5 : this.roads.entrySet()) {
         CompoundTag var6 = new CompoundTag();
         RoadFeedback.Road var7 = (RoadFeedback.Road)var5.getValue();
         var6.putLong("Pos", (Long)var5.getKey());
         var6.put("Intended", NbtUtils.writeBlockState(var7.intended));
         if (var7.reportAt >= 0L) {
            var6.putLong("ReportAt", var7.reportAt);
         }

         ListTag var8 = new ListTag();

         for (Entry var10 : var7.demand.entries().entrySet()) {
            CompoundTag var11 = new CompoundTag();
            var11.putInt("Id", (Integer)var10.getKey());
            var11.putLong("Tick", (Long)var10.getValue());
            var8.add(var11);
         }

         if (!var8.isEmpty()) {
            var6.put("Demand", var8);
         }

         var3.add(var6);
      }

      var1.put("Road", var3);
      return var1;
   }

   private static RoadFeedback load(CompoundTag var0, Provider var1) {
      RoadFeedback var2 = new RoadFeedback();
      ListTag var3 = var0.getList("Road", 10);
      RegistryLookup var4 = var1.lookupOrThrow(Registries.BLOCK);

      for (int var5 = 0; var5 < Math.min(var3.size(), 32768); var5++) {
         CompoundTag var6 = var3.getCompound(var5);
         if (var6.contains("Pos", 4)) {
            BlockState var7 = NbtUtils.readBlockState(var4, var6.getCompound("Intended"));
            if (material(var7)) {
               RoadFeedback.Road var8 = new RoadFeedback.Road(var7);
               if (var6.contains("ReportAt", 4)) {
                  var8.reportAt = var6.getLong("ReportAt");
               }

               ListTag var9 = var6.getList("Demand", 10);

               for (int var10 = 0; var10 < Math.min(var9.size(), 16); var10++) {
                  CompoundTag var11 = var9.getCompound(var10);
                  if (var11.contains("Tick", 4)) {
                     var8.demand.add(var11.getInt("Id"), var11.getLong("Tick"));
                  }
               }

               var2.roads.putIfAbsent(var6.getLong("Pos"), var8);
            }
         }
      }

      return var2;
   }

   public static enum Result {
      UNAUTHORED,
      INVALID_ACTOR,
      INTACT,
      DUPLICATE,
      RECORDED,
      DEFERRED,
      OBSTRUCTED,
      REPAIRED;
   }

   private static final class Road {
      final BlockState intended;
      final RoadFeedbackDemand demand = new RoadFeedbackDemand();
      long reportAt = -1L;

      Road(BlockState var1) {
         this.intended = var1;
      }
   }
}
