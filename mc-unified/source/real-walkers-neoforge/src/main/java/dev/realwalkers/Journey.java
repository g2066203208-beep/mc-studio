package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

final class Journey {
   private static final int PAUSE = 22;
   private static final double STEP = 0.2;
   private final List<BlockPos> nodes;
   private int index = 1;
   private int rest = 22;
   private boolean nightRest;
   private boolean completed;

   Journey(List<BlockPos> var1) {
      this.nodes = List.copyOf(var1);
   }

   boolean done() {
      return this.completed;
   }

   void tick(Walker var1, ServerLevel var2) {
      if (!this.completed && !var2.players().isEmpty()) {
         long var3 = (long)Math.floorMod(var2.getDayTime(), 24000);
         boolean var5 = var3 >= 13000L && var3 < 23000L;
         if (this.nightRest) {
            if (var5) {
               return;
            }

            this.nightRest = false;
            LogUtils.getLogger().info("[Public Journey] DAWN actor={} node={} position={}", new Object[]{var1.getUUID(), this.index - 1, var1.blockPosition()});
         }

         if (this.rest <= 0) {
            BlockPos var6 = this.nodes.get(this.index);
            if (var2.hasChunkAt(var6) && var1.onGround()) {
               double var7 = (double)var6.getX() + 0.5 - var1.getX();
               double var9 = (double)var6.getZ() + 0.5 - var1.getZ();
               double var11 = Math.hypot(var7, var9);
               if (var11 <= 0.08) {
                  LogUtils.getLogger()
                     .info("[Public Journey] ARRIVE actor={} node={} pos={} daytime={}", new Object[]{var1.getUUID(), this.index, var1.blockPosition(), var3});
                  if (this.index == this.nodes.size() - 1) {
                     this.completed = true;
                     LogUtils.getLogger()
                        .info(
                           "[Public Journey] REACHED B actor={} start={} end={} routeDistance={}",
                           new Object[]{
                              var1.getUUID(), this.nodes.getFirst(), this.nodes.getLast(), this.nodes.getFirst().distManhattan((Vec3i)this.nodes.getLast())
                           }
                        );
                  } else {
                     this.index++;
                     this.rest = 22;
                     if (var5) {
                        this.beginNight(var1);
                     }
                  }
               } else {
                  double var13 = Math.min(0.2, var11);
                  BlockPos var15 = BlockPos.containing(var1.getX() + var7 / var11 * (var13 + 0.16), var1.getY(), var1.getZ() + var9 / var11 * (var13 + 0.16));
                  if (var2.hasChunkAt(var15)
                     && var2.getBlockState(var15.below()).isFaceSturdy(var2, var15.below(), Direction.UP)
                     && var2.isEmptyBlock(var15)
                     && var2.isEmptyBlock(var15.above())) {
                     float var16 = (float)(Mth.atan2(var9, var7) * 180.0 / Math.PI) - 90.0F;
                     var1.setYRot(var16);
                     var1.setYHeadRot(var16);
                     var1.setYBodyRot(var16);
                     var1.move(MoverType.SELF, new Vec3(var7 / var11 * var13, 0.0, var9 / var11 * var13));
                  } else {
                     if (var2.getGameTime() % 20L == 0L) {
                        RoadFeedback.arrived(var2, var15.below(), Math.max(1, var1.getUUID().hashCode() & 2147483647));
                     }
                  }
               }
            }
         } else if (var5) {
            this.beginNight(var1);
         } else {
            this.rest--;
         }
      }
   }

   private void beginNight(Walker var1) {
      this.nightRest = true;
      LogUtils.getLogger().info("[Public Journey] NIGHT REST actor={} node={} position={}", new Object[]{var1.getUUID(), this.index - 1, var1.blockPosition()});
   }

   CompoundTag save() {
      CompoundTag var1 = new CompoundTag();
      var1.putLongArray("Nodes", this.nodes.stream().mapToLong(BlockPos::asLong).toArray());
      var1.putInt("Index", this.index);
      var1.putInt("Rest", this.rest);
      var1.putBoolean("NightRest", this.nightRest);
      var1.putBoolean("Completed", this.completed);
      return var1;
   }

   static Journey load(CompoundTag var0) {
      long[] var1 = var0.getLongArray("Nodes");
      if (var1.length >= 2 && var1.length <= 128) {
         List var2 = Arrays.stream(var1).mapToObj(BlockPos::of).toList();

         for (int var3 = 1; var3 < var2.size(); var3++) {
            if (((BlockPos)var2.get(var3)).distManhattan((Vec3i)var2.get(var3 - 1)) > 17) {
               return null;
            }
         }

         Journey var4 = new Journey(var2);
         var4.index = Math.clamp((long)var0.getInt("Index"), 1, var2.size() - 1);
         var4.rest = Math.clamp((long)var0.getInt("Rest"), 0, 22);
         var4.nightRest = var0.getBoolean("NightRest");
         var4.completed = var0.getBoolean("Completed");
         return var4;
      } else {
         return null;
      }
   }
}
