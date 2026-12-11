package dev.realwalkers;

import angelgate.Gate;
import com.mojang.logging.LogUtils;
import dev.cloudwindow.HeavenReturnScene;
import java.util.Comparator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent.Post;

@EventBusSubscriber(
   modid = "realwalkers"
)
public final class HeavenDownlink {
   private static final double RETURN_Y = 126.0;
   private static final double WARM_DISTANCE = 12.0;
   private static final double SCENE_DISTANCE = 27.0;
   private static final TicketType<ChunkPos> NEARBY = TicketType.create("realwalkers_heaven_return", Comparator.comparingLong(ChunkPos::toLong), 36);

   private HeavenDownlink() {
   }

   @SubscribeEvent
   public static void entity(Post var0) {
      Entity var1 = var0.getEntity();
      if (!(var1 instanceof Player)
         && !var1.isPassenger()
         && !var1.isRemoved()
         && !(var1.getY() >= 126.0)
         && var1.level() instanceof ServerLevel var2
         && var2.dimension().equals(Gate.HEAVEN)) {
         ServerLevel var7 = var2.getServer().getLevel(Level.OVERWORLD);
         if (var7 != null && var1.canChangeDimensions(var2, var7)) {
            Vec3 var4 = new Vec3(var1.getX(), (double)var7.getMaxBuildHeight() + 2.0, var1.getZ());
            Vec3 var5 = var1.getDeltaMovement();
            Entity var6 = var1.changeDimension(
               new DimensionTransition(
                  var7, var4, var5, var1.getYRot(), var1.getXRot(), DimensionTransition.PLACE_PORTAL_TICKET.then(var0x -> var0x.fallDistance = 0.0F)
               )
            );
            if (var6 != null && Boolean.getBoolean("realwalkers.heaven.traceReturn")) {
               LogUtils.getLogger().info("HEAVEN_DOWNLINK entity={} returned to {} with velocity {}", new Object[]{var1.getType().toShortString(), var4, var5});
            }
         }
      }
   }

   @SubscribeEvent
   public static void player(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post var0) {
      if (var0.getEntity() instanceof ServerPlayer var1 && var1.isAlive() && !var1.isPassenger() && var1.serverLevel().dimension().equals(Gate.HEAVEN)) {
         double var13 = var1.getY();
         if (var13 > 153.0) {
            HeavenReturnScene.forget(var1);
            return;
         }

         ServerLevel var4 = var1.server.getLevel(Level.OVERWORLD);
         if (var4 == null) {
            return;
         }

         Vec3 var5 = var1.getDeltaMovement();
         if (var13 >= 126.0) {
            HeavenReturnScene.warm(var1, var4);
            if (var13 <= 138.0 && var5.y < 0.0 && Math.floorMod(var1.tickCount + var1.getId(), 8) == 0) {
               ChunkPos var14 = var1.chunkPosition();
               var4.getChunkSource().addRegionTicket(NEARBY, var14, 2, var14);
            }

            return;
         }

         ChunkPos var6 = var1.chunkPosition();
         var1.serverLevel().getChunkSource().addRegionTicket(NEARBY, var6, 2, var6);
         double var7 = var1.getX();
         double var9 = var1.getZ();
         double var11 = (double)var4.getMaxBuildHeight() + 2.0;
         var1.teleportTo(var4, var7, var11, var9, var1.getYRot(), var1.getXRot());
         HeavenReturnScene.forget(var1);
         var1.setDeltaMovement(var5);
         var1.hurtMarked = true;
         var1.fallDistance = 0.0F;
         LogUtils.getLogger()
            .info(
               "HEAVEN_DOWNLINK returned {} from y={} to ({},{},{}) preserving velocity {}",
               new Object[]{var1.getGameProfile().getName(), var13, var7, var11, var9, var5}
            );
         return;
      }
   }
}
