package dev.realwalkers;

import angelgate.Gate;
import com.mojang.logging.LogUtils;
import java.util.Comparator;
import java.util.HashSet;
import java.util.PriorityQueue;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent.BreakEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent.Detonate;
import net.neoforged.neoforge.event.tick.LevelTickEvent.Post;

@EventBusSubscriber(
   modid = "realwalkers"
)
public final class HeavenFloorRepair {
   private static final int DELAY = 60;
   private static final int MAX_PER_TICK = 20;
   private static final WeakHashMap<ServerLevel, HeavenFloorRepair.Queue> worldQueues = new WeakHashMap<>();

   private HeavenFloorRepair() {
   }

   private static boolean floor(int var0) {
      return var0 == 127 || var0 == 126;
   }

   private static void schedule(ServerLevel var0, BlockPos var1) {
      if (floor(var1.getY()) && var0.getBlockState(var1).is((Block)Gate.CLOUD_BLOCK.get())) {
         HeavenFloorRepair.Queue var2 = worldQueues.computeIfAbsent(var0, var0x -> new HeavenFloorRepair.Queue());
         BlockPos var3 = var1.immutable();
         if (var2.pending.add(var3)) {
            var2.work.add(new HeavenFloorRepair.Repair(var3, var0.getGameTime() + 60L));
         }
      }
   }

   @SubscribeEvent(
      priority = EventPriority.LOWEST
   )
   public static void breakFloor(BreakEvent var0) {
      if (var0.getLevel() instanceof ServerLevel var1 && var1.dimension().equals(Gate.HEAVEN)) {
         schedule(var1, var0.getPos());
      }
   }

   @SubscribeEvent
   public static void blastFloor(Detonate var0) {
      if (var0.getLevel() instanceof ServerLevel var1 && var1.dimension().equals(Gate.HEAVEN)) {
         for (BlockPos var3 : var0.getAffectedBlocks()) {
            schedule(var1, var3);
         }
      }
   }

   @SubscribeEvent
   public static void fill(Post var0) {
      if (var0.getLevel() instanceof ServerLevel var1 && var1.dimension().equals(Gate.HEAVEN)) {
         HeavenFloorRepair.Queue var7 = worldQueues.get(var1);
         if (var7 == null) {
            return;
         }

         long var3 = var1.getGameTime();

         for (int var5 = 0; var5 < 20 && !var7.work.isEmpty() && var7.work.peek().at <= var3; var5++) {
            HeavenFloorRepair.Repair var6 = var7.work.remove();
            if (!var1.hasChunkAt(var6.pos)) {
               var7.work.add(new HeavenFloorRepair.Repair(var6.pos, var3 + 200L));
            } else {
               var7.pending.remove(var6.pos);
               if (var1.isEmptyBlock(var6.pos)) {
                  var1.setBlock(var6.pos, ((Block)Gate.CLOUD_BLOCK.get()).defaultBlockState(), 18);
                  if (Boolean.getBoolean("realwalkers.heaven.traceRepair")) {
                     LogUtils.getLogger().info("HEAVEN_FLOOR repaired {}", var6.pos);
                  }
               }
            }
         }

         if (var7.work.isEmpty()) {
            worldQueues.remove(var1);
         }

         return;
      }
   }

   private static final class Queue {
      final PriorityQueue<HeavenFloorRepair.Repair> work = new PriorityQueue<>(Comparator.comparingLong(HeavenFloorRepair.Repair::at));
      final HashSet<BlockPos> pending = new HashSet<>();
   }

   private static record Repair(BlockPos pos, long at) {
   }
}
