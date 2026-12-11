package dev.cloudwindow;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class HeavenReturnScene {
   private static final Logger LOG = LoggerFactory.getLogger("heaven_return_prewarm");
   private static final boolean ENABLED = Boolean.getBoolean("realwalkers.heaven.prewarmReturn");
   private static final TicketType<ChunkPos> RETURN_PREVIEW = TicketType.create(
      "realwalkers_heaven_return_preview", Comparator.comparingLong(ChunkPos::toLong), 60
   );
   private static final Map<ServerPlayer, HeavenReturnScene.Stage> ACTIVE = new WeakHashMap<>();
   private static final int LEAD_TICKS = 5;
   private static final int REFRESH_TICKS = 190;
   private static final int MAX_BYTES = 900000;

   private HeavenReturnScene() {
   }

   public static void forget(ServerPlayer var0) {
      ACTIVE.remove(var0);
   }

   public static void warm(ServerPlayer var0, ServerLevel var1) {
      if (ENABLED && !var0.isPassenger() && !var0.isRemoved()) {
         ServerLevel var2 = var0.serverLevel();
         long var3 = var2.getGameTime();
         Vec3 var5 = var0.getDeltaMovement();
         int var6 = Mth.floor(var0.getX() + Mth.clamp(var5.x * 5.0, -7.0, 7.0));
         int var7 = Mth.floor(var0.getZ() + Mth.clamp(var5.z * 5.0, -7.0, 7.0));
         HeavenReturnScene.Stage var8 = ACTIVE.get(var0);
         boolean var9 = var8 != null && var8.contains(var6 >> 4, var7 >> 4) && var8.contains(var0.getBlockX() >> 4, var0.getBlockZ() >> 4);
         if (var8 == null || !var9 && var3 - var8.created >= 18L || var3 - var8.created >= 190L) {
            var8 = new HeavenReturnScene.Stage(var6 - 8 >> 4, var7 - 8 >> 4, var3);
            ACTIVE.put(var0, var8);
            LOG.info(
               "HEAVEN_WARM staged token={} Overworld patch minChunk={},{} from {}", new Object[]{var8.token, var8.cx, var8.cz, var2.dimension().location()}
            );
         }

         if (!var8.failed && var8.next < 4) {
            Optional var10 = var1.dimensionTypeRegistration().unwrapKey();
            if (var10.isEmpty()) {
               var8.failed = true;
            } else {
               if ((var3 - var8.created) % 16L == 0L) {
                  ChunkPos var11 = new ChunkPos(var8.cx, var8.cz);
                  ChunkPos var12 = new ChunkPos(var8.cx + 1, var8.cz + 1);
                  var1.getChunkSource().addRegionTicket(RETURN_PREVIEW, var11, 1, var11);
                  var1.getChunkSource().addRegionTicket(RETURN_PREVIEW, var12, 1, var12);
               }

               int var21 = var8.cx + (var8.next & 1);
               int var22 = var8.cz + (var8.next >> 1);
               LevelChunk var13 = var1.getChunkSource().getChunkNow(var21, var22);
               if (var13 != null) {
                  try {
                     RegistryFriendlyByteBuf var14 = new RegistryFriendlyByteBuf(Unpooled.buffer(), var1.registryAccess());

                     try {
                        ClientboundLevelChunkWithLightPacket var15 = new ClientboundLevelChunkWithLightPacket(
                           var13, var1.getChunkSource().getLightEngine(), null, null
                        );
                        ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(var14, var15);
                        if (var14.readableBytes() <= 900000) {
                           PacketDistributor.sendToPlayer(
                              var0,
                              new ScenePackets.Piece(
                                 var8.token,
                                 var1.dimension().location(),
                                 ((ResourceKey)var10.get()).location(),
                                 BiomeManager.obfuscateSeed(var1.getSeed()),
                                 var1.getChunkSource().getGenerator() instanceof FlatLevelSource,
                                 var1.getMaxBuildHeight() + 2,
                                 var21,
                                 var22,
                                 ByteBufUtil.getBytes(var14)
                              ),
                              new CustomPacketPayload[0]
                           );
                           if (++var8.next == 4) {
                              LOG.info("HEAVEN_WARM streamed four actual Overworld chunks minChunk={},{} token={}", new Object[]{var8.cx, var8.cz, var8.token});
                           }

                           return;
                        }

                        var8.failed = true;
                     } finally {
                        var14.release();
                     }
                  } catch (LinkageError | RuntimeException var20) {
                     var8.failed = true;
                     LOG.warn("HEAVEN_WARM cancelled this preview without affecting actual return", var20);
                  }
               }
            }
         }
      }
   }

   private static final class Stage {
      final UUID token = UUID.randomUUID();
      final int cx;
      final int cz;
      final long created;
      int next;
      boolean failed;

      Stage(int var1, int var2, long var3) {
         this.cx = var1;
         this.cz = var2;
         this.created = var3;
      }

      boolean contains(int var1, int var2) {
         return var1 >= this.cx && var1 <= this.cx + 1 && var2 >= this.cz && var2 <= this.cz + 1;
      }
   }
}
