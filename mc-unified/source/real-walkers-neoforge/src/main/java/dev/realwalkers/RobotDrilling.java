package dev.realwalkers;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.kinetics.base.BlockBreakingKineticBlockEntity;
import com.simibubi.create.content.kinetics.drill.DrillBlock;
import com.simibubi.create.content.kinetics.drill.DrillBlockEntity;
import com.simibubi.create.foundation.utility.BlockHelper;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.ClipContext.Block;
import net.minecraft.world.level.ClipContext.Fluid;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult.Type;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.neoforged.neoforge.event.level.BlockEvent.BreakEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;

@EventBusSubscriber(
   modid = "realwalkers"
)
public final class RobotDrilling {
   private static final boolean ENABLED = Boolean.getBoolean("realwalkers.robot.drill");
   private static final boolean TRACE = Boolean.getBoolean("realwalkers.robot.drillTrace");
   private static final TicketType<ChunkPos> DRIVE = TicketType.create("realwalkers_robot_drill", Comparator.comparingLong(ChunkPos::toLong), 45);
   private static final Map<ServerPlayer, RobotDrilling.Run> RUNS = new WeakHashMap<>();
   private static final double FACE_REACH = 0.16;

   private RobotDrilling() {
   }

   private static RobotDrilling.Bounds bounds(RobotAssembly.Cell var0) {
      String var2 = var0.part();

      byte var1 = switch (var2) {
         case "头部" -> 0;
         case "左腿" -> 4;
         case "右腿" -> 5;
         default -> 1;
      };
      double var12 = (double)((var0.x() - 1) * 4);
      double var4 = (double)(24 - (var0.y() + 1) * 3);
      double var6 = -2.0;
      double var8 = 4.0;
      double var10 = 3.0;
      if (var1 == 0) {
         var4 = (double)((9 - var0.y()) * 4 - 8);
         var10 = 4.0;
         var6 = (double)(-4 * var0.z());
      }

      if (var1 == 4) {
         var12 += 0.1;
      }

      if (var1 == 5) {
         var12 -= 0.1;
      }

      return new RobotDrilling.Bounds(var12 / 16.0, var4 / 16.0, var6 / 16.0, var8 / 16.0, var10 / 16.0, 0.25);
   }

   static Vec3 worldAxis(Direction var0, float var1) {
      return new Vec3((double)var0.getStepX(), (double)var0.getStepY(), (double)var0.getStepZ()).yRot((float)Math.toRadians((double)(-var1)));
   }

   private static BlockHitResult hit(ServerPlayer var0, RobotDrilling.Bounds var1, double var2, Direction var4) {
      ServerLevel var5 = var0.serverLevel();
      float var6 = var0.yBodyRot;
      Vec3 var7 = new Vec3(var1.x + var1.w * 0.5, var2 - var1.y - var1.h * 0.5, -var1.z - var1.d * 0.5)
         .yRot((float)Math.toRadians((double)(-var6)))
         .add(var0.position());
      Vec3 var8 = worldAxis(var4, var6);

      double var9 = switch (var4.getAxis()) {
         case X -> var1.w * 0.5;
         case Y -> var1.h * 0.5;
         case Z -> var1.d * 0.5;
         default -> throw new MatchException(null, null);
      };
      Vec3 var11 = var7.add(var8.scale(var9 - 0.01));
      Vec3 var12 = var11.add(var8.scale(0.16));
      return var5.hasChunkAt(BlockPos.containing(var11)) && var5.hasChunkAt(BlockPos.containing(var12))
         ? var5.clip(new ClipContext(var11, var12, Block.OUTLINE, Fluid.NONE, var0))
         : null;
   }

   private static void configure(RobotDrilling.Run var0, RobotBody.Shape var1, ServerPlayer var2) {
      var0.jobs.values().forEach(RobotDrilling.Progress::clear);
      var0.jobs.clear();
      var0.shape = var1;
      var0.origin = null;
      var0.bottom = 0.0;
      ArrayList var3 = new ArrayList();

      for (int var4 = 0; var4 < var1.states().length; var4++) {
         BlockState var5 = net.minecraft.world.level.block.Block.stateById(var1.states()[var4]);
         if (!var5.isAir()) {
            RobotDrilling.Bounds var6 = bounds(RobotAssembly.CELLS[var4]);
            var0.bottom = Math.max(var0.bottom, var6.bottom());
            if (var5.getBlock() instanceof DrillBlock) {
               var3.add(new RobotDrilling.Mount(var4, var6));
            }
         }
      }

      var0.mounts = List.copyOf(var3);
      if (!var3.isEmpty()) {
         var0.origin = RobotWorkshop.assemblyOrigin(var2);
      }
   }

   private static void clear(RobotDrilling.Run var0, int var1) {
      RobotDrilling.Progress var2 = var0.jobs.remove(var1);
      if (var2 != null) {
         var2.clear();
      }
   }

   private static void stop(ServerPlayer var0) {
      RobotDrilling.Run var1 = RUNS.remove(var0);
      if (var1 != null) {
         var1.jobs.values().forEach(RobotDrilling.Progress::clear);
      }
   }

   @SubscribeEvent
   public static void logout(PlayerLoggedOutEvent var0) {
      if (var0.getEntity() instanceof ServerPlayer var1) {
         stop(var1);
      }
   }

   @SubscribeEvent
   public static void tick(Post var0) {
      if (ENABLED && var0.getEntity() instanceof ServerPlayer var1) {
         RobotBody.Shape var24 = RobotBody.shape(var1);
         ServerLevel var3 = var1.serverLevel();
         if (var24 != null
            && !var24.boxes().isEmpty()
            && var1.isAlive()
            && !var1.isSpectator()
            && var1.mayBuild()
            && !var3.dimension().equals(RobotWorkshop.LEVEL)) {
            RobotDrilling.Run var4 = RUNS.computeIfAbsent(var1, var0x -> new RobotDrilling.Run());
            if (var4.shape != var24) {
               configure(var4, var24, var1);
            }

            if (!var4.mounts.isEmpty()) {
               ServerLevel var5 = var1.server.getLevel(RobotWorkshop.LEVEL);
               if (var5 == null) {
                  stop(var1);
               } else {
                  long var6 = var3.getGameTime();
                  if (var6 % 12L == 0L) {
                     HashSet<ChunkPos> var8 = new HashSet<>();

                     for (RobotDrilling.Mount var10 : var4.mounts) {
                        var8.add(new ChunkPos(RobotAssembly.CELLS[var10.index].world(var4.origin)));
                     }

                     for (ChunkPos var28 : var8) {
                        var5.getChunkSource().addRegionTicket(DRIVE, var28, 2, var28);
                     }
                  }

                  Vec3 var25 = var1.getDeltaMovement();
                  if (!var1.isPassenger() && !var1.isSwimming() && !var1.isFallFlying() && !var1.isCrouching() && !(var25.horizontalDistanceSqr() > 0.0016)) {
                     for (RobotDrilling.Mount var29 : var4.mounts) {
                        int var11 = var29.index;
                        BlockPos var12 = RobotAssembly.CELLS[var11].world(var4.origin);
                        if (var5.hasChunkAt(var12) && var5.getBlockEntity(var12) instanceof DrillBlockEntity var13) {
                           float var30 = var13.getSpeed();
                           if (Float.isFinite(var30) && var30 != 0.0F && !var13.isOverStressed()) {
                              BlockState var15 = var13.getBlockState();
                              if (var15.getBlock() instanceof DrillBlock && var15.hasProperty(DrillBlock.FACING)) {
                                 Direction var16 = (Direction)var15.getValue(DrillBlock.FACING);
                                 BlockHitResult var17 = hit(var1, var29.bounds, var4.bottom, var16);
                                 if (var17 != null && var17.getType() == Type.BLOCK && var3.mayInteract(var1, var17.getBlockPos())) {
                                    BlockPos var18 = var17.getBlockPos();
                                    BlockState var19 = var3.getBlockState(var18);
                                    float var20 = var19.getDestroySpeed(var3, var18);
                                    if (!var13.canBreak(var19, var20)) {
                                       clear(var4, var11);
                                    } else {
                                       RobotDrilling.Progress var21 = var4.jobs.get(var11);
                                       if (var21 == null || var21.level != var3 || !var21.pos.equals(var18) || var21.state != var19) {
                                          clear(var4, var11);
                                          var21 = new RobotDrilling.Progress(var3, var18, var19);
                                          var4.jobs.put(var11, var21);
                                       }

                                       if (var6 >= var21.next) {
                                          float var22 = Math.abs(var30 / 100.0F);
                                          var21.stage = var21.stage + Mth.clamp((int)(var22 / Math.max(1.0E-4F, var20)), 1, 10 - var21.stage);
                                          var3.playSound(null, var18, var19.getSoundType().getHitSound(), SoundSource.BLOCKS, 0.25F, 1.0F);
                                          if (var21.stage < 10) {
                                             var3.destroyBlockProgress(var21.id, var18, var21.stage);
                                             var21.next = var6 + (long)Math.max(1, (int)(var20 / var22) + 1);
                                          } else {
                                             BreakEvent var23 = new BreakEvent(var3, var18, var19, var1);
                                             if (!((BreakEvent)NeoForge.EVENT_BUS.post(var23)).isCanceled() && var3.getBlockState(var18) == var19) {
                                                BlockHelper.destroyBlock(
                                                   var3, var18, 1.0F, var2 -> net.minecraft.world.level.block.Block.popResource(var3, var18, var2)
                                                );
                                                if (TRACE) {
                                                   LogUtils.getLogger()
                                                      .info(
                                                         "ROBOT_DRILL_CONTACT cell={} facing={} rpm={} level={} at={} removed={}",
                                                         new Object[]{
                                                            var11, var16, var30, var3.dimension().location(), var18, var3.getBlockState(var18) != var19
                                                         }
                                                      );
                                                }
                                             }

                                             clear(var4, var11);
                                          }
                                       }
                                    }
                                 } else {
                                    clear(var4, var11);
                                 }
                              } else {
                                 clear(var4, var11);
                              }
                           } else {
                              clear(var4, var11);
                           }
                        } else {
                           clear(var4, var11);
                        }
                     }
                  } else {
                     var4.jobs.values().forEach(RobotDrilling.Progress::clear);
                     var4.jobs.clear();
                  }
               }
            }
         } else {
            stop(var1);
         }
      }
   }

   public static void main(String[] var0) {
      for (Direction var4 : Direction.values()) {
         if (worldAxis(var4, 0.0F).distanceTo(new Vec3((double)var4.getStepX(), (double)var4.getStepY(), (double)var4.getStepZ())) > 1.0E-6) {
            throw new AssertionError("wrong direction " + var4);
         }
      }

      if (!(worldAxis(Direction.SOUTH, 90.0F).distanceTo(new Vec3(-1.0, 0.0, 0.0)) > 1.0E-6)
         && !(worldAxis(Direction.DOWN, 180.0F).distanceTo(new Vec3(0.0, -1.0, 0.0)) > 1.0E-6)) {
         System.out.println("ROBOT_DRILL_AXIS_OK six axes, cardinal yaw and vertical axis");
      } else {
         throw new AssertionError("rotation/contact direction");
      }
   }

   private static record Bounds(double x, double y, double z, double w, double h, double d) {
      double bottom() {
         return this.y + this.h;
      }
   }

   private static record Mount(int index, RobotDrilling.Bounds bounds) {
   }

   private static final class Progress {
      final ServerLevel level;
      final BlockPos pos;
      final BlockState state;
      final int id = BlockBreakingKineticBlockEntity.NEXT_BREAKER_ID.incrementAndGet();
      int stage;
      long next;

      Progress(ServerLevel var1, BlockPos var2, BlockState var3) {
         this.level = var1;
         this.pos = var2.immutable();
         this.state = var3;
      }

      void clear() {
         this.level.destroyBlockProgress(this.id, this.pos, -1);
      }
   }

   private static final class Run {
      final Map<Integer, RobotDrilling.Progress> jobs = new HashMap<>();
      RobotBody.Shape shape;
      List<RobotDrilling.Mount> mounts = List.of();
      BlockPos origin;
      double bottom;
   }
}
