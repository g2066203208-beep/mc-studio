package dev.realwalkers;

import java.util.HashSet;
import com.mojang.logging.LogUtils;
import dev.realwalkers.worldgen.NationSurvey;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

final class Commute {
   static final int VISIT_TICKS = 160;
   static final int HOME_TICKS = 40;
   static final int[] GRID = new int[]{8, 4, 12, 1, 14};
   final String roadName;
   private Commute.Phase phase = Commute.Phase.TO_B;
   private int index;
   private int remaining;
   private int picks;
   private long retry;

   Commute(String var1) {
      this.roadName = var1;
   }

   String status() {
      return this.roadName + " | " + this.phase.name() + " | waypoint " + (this.index + 1) + " | wait " + this.remaining;
   }

   static Commute load(CompoundTag var0) {
      String var1 = var0.getString("Road");
      if (!SettlementMap.validName(var1)) {
         return null;
      } else {
         Commute var2 = new Commute(var1);

         try {
            var2.phase = Commute.Phase.valueOf(var0.getString("Phase"));
         } catch (IllegalArgumentException var4) {
            return null;
         }

         var2.index = Math.clamp((long)var0.getInt("Index"), 0, SettlementMap.MAX_VERIFIED_NODES-1);
         var2.remaining = Math.clamp((long)var0.getInt("Remaining"), 0, 160);
         var2.picks = var0.getInt("Picks");
         return var2;
      }
   }

   CompoundTag save() {
      CompoundTag var1 = new CompoundTag();
      var1.putString("Road", this.roadName);
      var1.putString("Phase", this.phase.name());
      var1.putInt("Index", this.index);
      var1.putInt("Remaining", this.remaining);
      var1.putInt("Picks", this.picks);
      return var1;
   }

   void tick(Walker var1, ServerLevel var2) {
      SettlementMap var3 = SettlementMap.get(var2);
      SettlementMap.Road var4 = var3.road(this.roadName);
      if (var3.complete(var4)) {
         boolean verified=var3.hasVerifiedNodes(this.roadName);
         List var5 = var3.nodes(this.roadName);
         List var6 = var4.chunks();
         int var7 = (var5.isEmpty() ? var6.size() : var5.size()) - 1;
         this.index = Math.clamp((long)this.index, 0, var7);
         switch (this.phase) {
            case TO_B:
            case TO_A:
               boolean var15 = this.phase == Commute.Phase.TO_B;
               if (!var5.isEmpty()) {
                  BlockPos var17 = (BlockPos)var5.get(this.index);
                  if (verified ? reachedVerified(var1,var17) : var1.reached(var17)) {
                     if(verified && NationSurvey.ENABLED)
                        LogUtils.getLogger().info("[Nation Commute] road={}, npc={}, leg={}, index={}, at={}",
                           roadName,var1.getUUID(),phase,index,var1.position());
                     if (var15 && this.index == var7) {
                        this.change(var1, Commute.Phase.VISIT_B, var7, 160);
                        return;
                     }

                     if (!var15 && this.index == 0) {
                        this.change(var1, Commute.Phase.HOME_A, 0, 40);
                        return;
                     }

                     this.index += var15 ? 1 : -1;
                     var1.getNavigation().stop();
                     this.retry = 0L;
                     var17 = (BlockPos)var5.get(this.index);
                  }

                  if (var1.getNavigation().isDone() && (long)var1.tickCount >= this.retry && var2.hasChunkAt(var17)) {
                     this.retry = (long)(var1.tickCount + 16);
                     HashSet var19 = new HashSet(var6);
                     var19.addAll(var3.town(var4.a()));
                     var19.addAll(var3.town(var4.b()));
                     var1.commuteTarget(var17, var19, false);
                     return;
                  }

                  return;
               }

               ChunkPos var16 = (ChunkPos)var6.get(this.index);
               if (var16.equals(var1.chunkPosition())) {
                  if (var15 && this.index == var7) {
                     this.change(var1, Commute.Phase.VISIT_B, var7, 160);
                     return;
                  }

                  if (!var15 && this.index == 0) {
                     this.change(var1, Commute.Phase.HOME_A, 0, 40);
                     return;
                  }

                  this.index += var15 ? 1 : -1;
                  var1.getNavigation().stop();
                  this.retry = 0L;
                  var16 = (ChunkPos)var6.get(this.index);
               }

               if (!var1.getNavigation().isDone() || (long)var1.tickCount < this.retry) {
                  return;
               }

               this.retry = (long)(var1.tickCount + 18);
               int var18 = this.index - (var15 ? 1 : -1);
               HashSet var11 = new HashSet();
               var11.add(var16);
               if (var18 >= 0 && var18 <= var7) {
                  var11.add((ChunkPos)var6.get(var18));
               } else {
                  var11.addAll(var3.town(var15 ? var4.a() : var4.b()));
               }

               if (var11.contains(var1.chunkPosition())) {
                  this.seek(var1, var16, var11, false);
               }
               break;
            case VISIT_B:
               Set var8 = var3.town(var4.b());
               if (!var8.contains(var1.chunkPosition())) {
                  return;
               }

               if (this.remaining-- <= 0) {
                  this.change(var1, Commute.Phase.TO_A, var7, 0);
                  return;
               }

               if (var1.getNavigation().isDone() && (long)var1.tickCount >= this.retry) {
                  this.retry = (long)(var1.tickCount + 22);
                  List var9 = List.copyOf(var8);
                  long var10 = var1.getUUID().getLeastSignificantBits();
                  int var12 = Math.floorMod(var10 + (long)this.picks, var9.size());

                  for (int var13 = 0; var13 < Math.min(4, var9.size()); var13++) {
                     ChunkPos var14 = (ChunkPos)var9.get((var12 + var13) % var9.size());
                     if (this.seek(var1, var14, var8, true)) {
                        return;
                     }
                  }
               }
               break;
            case HOME_A:
               if (this.remaining-- <= 0) {
                  this.change(var1, Commute.Phase.TO_B, 0, 0);
               }
         }
      }
   }

   private static boolean reachedVerified(Walker walker,BlockPos point) {
      return walker.onGround() && walker.getBlockX()==point.getX() && walker.getBlockZ()==point.getZ()
         && Math.abs(walker.getY()-point.getY())<.45;
   }

   private void change(Walker var1, Commute.Phase var2, int var3, int var4) {
      this.phase = var2;
      this.index = var3;
      this.remaining = var4;
      this.retry = 0L;
      var1.getNavigation().stop();
   }

   private boolean seek(Walker var1, ChunkPos var2, Set<ChunkPos> var3, boolean var4) {
      if (!var1.level().hasChunk(var2.x, var2.z)) {
         return false;
      } else {
         int var5 = var4 ? Math.floorMod(var1.getUUID().getLeastSignificantBits() + (long)this.picks * 11L, 25) : Math.floorMod(this.picks, 25);
         this.picks += 5;

         for (int var6 = 0; var6 < 5; var6++) {
            int var7 = (var5 + var6) % 25;
            int var8 = var2.getMinBlockX() + GRID[var7 / 5];
            int var9 = var2.getMinBlockZ() + GRID[var7 % 5];
            if (var1.level().hasChunkAt(new BlockPos(var8, var1.getBlockY(), var9))) {
               for (int var10 = 0; var10 <= 8; var10++) {
                  for (byte var11 = 1; var11 >= -1; var11 -= 2) {
                     BlockPos var12 = new BlockPos(var8, var1.getBlockY() + var11 * var10, var9);
                     if (var1.commuteTarget(var12, var3, var4)) {
                        return true;
                     }

                     if (var10 == 0) {
                        break;
                     }
                  }
               }
            }
         }

         return false;
      }
   }

   private static enum Phase {
      TO_B,
      VISIT_B,
      TO_A,
      HOME_A;
   }
}
