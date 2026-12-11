package dev.cloudwindow;

import angelgate.Gate;
import angelgate.PortalBridge;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class NativeCloud {
   private static final Logger LOG = LoggerFactory.getLogger("native_cloud_window");
   private static final HashMap<UUID, NativeCloud.Open> active = new HashMap<>();
   private static final TicketType<BlockPos> VIEW = TicketType.create("native_cloud_preview", Vec3i::compareTo, 240);
   private static final TicketType<BlockPos> APPROACH = TicketType.create("native_cloud_approach", Vec3i::compareTo, 65);
   private static final BlockPos MAIN_PANE = new BlockPos(0, Gate.ALTITUDE, 0);
   private static final BlockPos HEAVEN_PANE = new BlockPos(0, 127, 0);
   private static final boolean CROSS_TEST = Boolean.getBoolean("nativecloud.nativeTransportTest");

   public NativeCloud(IEventBus var1) {
      var1.addListener(NativeCloud::packets);
      NeoForge.EVENT_BUS.addListener(NativeCloud::tick);
      PortalBridge.register(NativeCloud::open);
   }

   private static void packets(RegisterPayloadHandlersEvent var0) {
      var0.registrar("5")
         .playToClient(Preview.TYPE, Preview.CODEC, (var0x, var1) -> var1.enqueueWork(() -> PreviewClient.receive(var0x)))
         .playToClient(ScenePackets.Piece.TYPE, ScenePackets.Piece.CODEC, (var0x, var1) -> var1.enqueueWork(() -> {
               if (SceneClient.receive(var0x)) {
                  var1.reply(new ScenePackets.Ready(var0x.gate()));
               }
            }))
         .playToServer(ScenePackets.Ready.TYPE, ScenePackets.Ready.CODEC, (var0x, var1) -> var1.enqueueWork(() -> {
               NativeCloud.Open var2 = active.get(var1.player().getUUID());
               if (var2 != null && var2.sceneId.equals(var0x.gate()) && var2.nextPiece == 4 && var1.player().level() == var2.a.source()) {
                  var2.sceneReady = true;
               }
            }));
   }

   private static Runnable open(PortalBridge.Aperture var0) {
      if (active.containsKey(var0.owner())) {
         throw new IllegalStateException("Only one open gate per angel");
      } else {
         ServerLevel var1 = var0.source().getServer().getLevel(var0.dimension());
         if (var1 == null) {
            throw new IllegalArgumentException("Heaven missing");
         } else {
            NativeCloud.Open var2 = new NativeCloud.Open(var0, var1);
            var1.getChunkSource().addRegionTicket(VIEW, new ChunkPos(var2.center), 2, var2.center);
            active.put(var0.owner(), var2);
            return () -> {
               active.remove(var0.owner(), var2);
               var1.getChunkSource().removeRegionTicket(VIEW, new ChunkPos(var2.center), 2, var2.center);
               ServerPlayer var3 = var0.source().getServer().getPlayerList().getPlayer(var0.owner());
               if (var3 != null) {
                  PacketDistributor.sendToPlayer(
                     var3,
                     new Preview(var0.pane(), false, var2.up(), var0.destination().x, var0.destination().y, var0.destination().z, List.of()),
                     new CustomPacketPayload[0]
                  );
               }
            };
         }
      }
   }

   private static void tick(Post var0) {
      if (var0.getServer().getTickCount() % 10 == 0) {
         warmApproachingPlayers(var0);
      }

      for (NativeCloud.Open var2 : List.copyOf(active.values())) {
         WindowGeometry.Opening var3 = new WindowGeometry.Opening(vec(var2.a.origin()), var2.up() ? WindowGeometry.Face.DOWN : WindowGeometry.Face.UP, 1.0, 1.0);
         boolean var4 = chunksReady(var2);
         if (CROSS_TEST && var4) {
            passLooseEntities(var2, var3);
         }

         ServerPlayer var5 = var0.getServer().getPlayerList().getPlayer(var2.a.owner());
         if (var5 != null && var5.serverLevel() == var2.a.source() && !var2.traversed) {
            Vec3 var6 = var5.position().add(0.0, (double)var5.getEyeHeight(), 0.0);
            long var7 = var5.serverLevel().getGameTime();
            boolean var9 = var5.distanceToSqr(var2.a.origin()) < 256.0;
            if (var9 && var4 && !var2.sceneFailed && var2.nextPiece < 4) {
               sendNextPiece(var2, var5);
            }

            if (var7 >= var2.next && var9) {
               var2.next = var7 + (long)(var4 ? 20 : 2);
               if (var4) {
                  List var10 = snapshot(var2);
                  PacketDistributor.sendToPlayer(
                     var5,
                     new Preview(var2.a.pane(), true, var2.up(), var2.a.destination().x, var2.a.destination().y, var2.a.destination().z, var10),
                     new CustomPacketPayload[0]
                  );
                  if (!var2.sent) {
                     LOG.info(
                        "NATIVE_CLOUD SNAPSHOT world={} cells={} source={} dispatchMs={}",
                        new Object[]{var2.dst.dimension().location(), var10.size(), var2.a.pane(), (System.nanoTime() - var2.openedNs) / 1000000L}
                     );
                  }

                  var2.sent = true;
               }
            }

            if (CROSS_TEST && var2.sent && var2.sceneReady && var2.previous != null && var3.crossed(vec(var2.previous), vec(var6))) {
               Vec3 var12 = var2.a.destination();
               Vec3 var11 = var5.getDeltaMovement();
               var2.traversed = true;
               var5.teleportTo(
                  var2.dst,
                  var12.x + var6.x - var2.a.origin().x,
                  var12.y - (double)var5.getEyeHeight(),
                  var12.z + var6.z - var2.a.origin().z,
                  var5.getYRot(),
                  var5.getXRot()
               );
               if (var5.getAbilities().mayfly) {
                  var5.getAbilities().flying = true;
                  var5.onUpdateAbilities();
               }

               var5.setDeltaMovement(var11);
               var5.connection.send(new ClientboundSetEntityMotionPacket(var5));
               LOG.info("NATIVE_CLOUD native transport reached {}", var5.serverLevel().dimension().location());
            }

            var2.previous = var6;
         }
      }
   }

   private static void sendNextPiece(NativeCloud.Open var0, ServerPlayer var1) {
      int var2 = (var0.center.getX() - 8 >> 4) + (var0.nextPiece & 1);
      int var3 = (var0.center.getZ() - 8 >> 4) + (var0.nextPiece >> 1);
      ServerChunkCache var4 = var0.dst.getChunkSource();
      LevelChunk var5 = var4.getChunkNow(var2, var3);
      if (var5 != null) {
         RegistryFriendlyByteBuf var6 = new RegistryFriendlyByteBuf(Unpooled.buffer(), var0.dst.registryAccess());

         try {
            ClientboundLevelChunkWithLightPacket var7 = new ClientboundLevelChunkWithLightPacket(var5, var4.getLightEngine(), null, null);
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(var6, var7);
            if (var6.readableBytes() > 900000) {
               var0.sceneFailed = true;
               LOG.warn("Destination chunk {},{} is too large for portal preload; keeping portal transfer closed", var2, var3);
               return;
            }

            Optional var8 = var0.dst.dimensionTypeRegistration().unwrapKey();
            if (!var8.isEmpty()) {
               ScenePackets.Piece var9 = new ScenePackets.Piece(
                  var0.sceneId,
                  var0.dst.dimension().location(),
                  ((ResourceKey)var8.get()).location(),
                  BiomeManager.obfuscateSeed(var0.dst.getSeed()),
                  var0.dst.getChunkSource().getGenerator() instanceof FlatLevelSource,
                  var0.center.getY(),
                  var2,
                  var3,
                  ByteBufUtil.getBytes(var6)
               );
               var0.nextPiece++;
               PacketDistributor.sendToPlayer(var1, var9, new CustomPacketPayload[0]);
               return;
            }

            var0.sceneFailed = true;
         } finally {
            var6.release();
         }
      }
   }

   private static void warmApproachingPlayers(Post var0) {
      MinecraftServer var1 = var0.getServer();
      ServerLevel var2 = var1.overworld();
      ServerLevel var3 = var1.getLevel(Gate.HEAVEN);
      if (var3 != null) {
         boolean var4 = false;
         boolean var5 = false;
         Vec3 var6 = Vec3.atCenterOf(MAIN_PANE);
         Vec3 var7 = Vec3.atCenterOf(HEAVEN_PANE);

         for (ServerPlayer var9 : var1.getPlayerList().getPlayers()) {
            if (Gate.angel(var9) && !var9.isCreative() && !var9.isSpectator()) {
               if (var9.serverLevel() == var2 && var9.distanceToSqr(var6) < 324.0) {
                  var4 = true;
               }

               if (var9.serverLevel() == var3 && var9.distanceToSqr(var7) < 324.0) {
                  var5 = true;
               }

               if (var4 && var5) {
                  break;
               }
            }
         }

         if (var4 && var2.hasChunkAt(MAIN_PANE) && var2.getBlockState(MAIN_PANE).is((Block)Gate.PANE.get())) {
            var3.getChunkSource().addRegionTicket(APPROACH, new ChunkPos(HEAVEN_PANE), 2, HEAVEN_PANE);
         }

         if (var5 && var3.hasChunkAt(HEAVEN_PANE) && var3.getBlockState(HEAVEN_PANE).is((Block)Gate.PANE.get())) {
            var2.getChunkSource().addRegionTicket(APPROACH, new ChunkPos(MAIN_PANE), 2, MAIN_PANE);
         }
      }
   }

   private static void passLooseEntities(NativeCloud.Open var0, WindowGeometry.Opening var1) {
      Vec3 var2 = var0.a.origin();
      AABB var3 = new AABB(var2.x - 5.0, var2.y - 5.0, var2.z - 5.0, var2.x + 5.0, var2.y + 5.0, var2.z + 5.0);

      for (Entity var5 : var0.a.source().getEntities((Entity)null, var3, NativeCloud::canUseLooseGate)) {
         if (var5.canChangeDimensions(var0.a.source(), var0.dst)) {
            double var6 = (double)var5.getBbHeight() * 0.5;
            Vec3 var8 = new Vec3(var5.xo, var5.yo + var6, var5.zo);
            Vec3 var9 = var5.position().add(0.0, var6, 0.0);
            if (var1.crossed(vec(var8), vec(var9))) {
               double var10 = (var2.y - var8.y) / (var9.y - var8.y);
               Vec3 var12 = var8.lerp(var9, var10);
               double var13 = (double)var5.getBbWidth() * 0.5;
               if (!(Math.abs(var12.x - var2.x) + var13 > 0.5) && !(Math.abs(var12.z - var2.z) + var13 > 0.5)) {
                  double var15 = var0.up() ? (double)var0.center.getY() - 0.975 : var0.a.destination().y;
                  double var17 = var0.up() ? Math.max(0.025, var9.y - var2.y) : Math.min(-0.025, var9.y - var2.y);
                  Vec3 var19 = var0.a.destination();
                  Vec3 var20 = new Vec3(var19.x + var9.x - var2.x, var15 + var17 - (double)(var0.up() ? 0.0F : var5.getBbHeight()), var19.z + var9.z - var2.z);
                  if (var0.dst.noCollision(var5, var5.getBoundingBox().move(var20.subtract(var5.position())))) {
                     Entity var21 = var5.changeDimension(
                        new DimensionTransition(var0.dst, var20, var5.getDeltaMovement(), var5.getYRot(), var5.getXRot(), DimensionTransition.DO_NOTHING)
                     );
                     if (var21 != null && var21.level() == var0.dst) {
                        LOG.info(
                           "NATIVE_CLOUD entity crossed type={} world={} id={}",
                           new Object[]{var21.getType(), var0.dst.dimension().location(), var21.getUUID()}
                        );
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean canUseLooseGate(Entity var0) {
      return var0.isAlive()
         && !(var0 instanceof ServerPlayer)
         && !var0.isPassenger()
         && !var0.isVehicle()
         && (var0 instanceof LivingEntity || var0 instanceof ItemEntity || var0 instanceof Projectile || var0 instanceof FallingBlockEntity);
   }

   private static boolean chunksReady(NativeCloud.Open var0) {
      return var0.dst.hasChunkAt(var0.center.offset(-8, 0, -8))
         && var0.dst.hasChunkAt(var0.center.offset(8, 0, -8))
         && var0.dst.hasChunkAt(var0.center.offset(-8, 0, 8))
         && var0.dst.hasChunkAt(var0.center.offset(8, 0, 8));
   }

   private static List<Preview.Cell> snapshot(NativeCloud.Open var0) {
      ArrayList var1 = new ArrayList();

      for (int var2 = 0; var2 <= 15; var2++) {
         for (int var3 = -8; var3 <= 8; var3++) {
            for (int var4 = -8; var4 <= 8; var4++) {
               int var5 = var0.up() ? var2 : -var2;
               BlockPos var6 = var0.center.offset(var4, var5, var3);
               BlockState var7 = var0.dst.getBlockState(var6);
               if (!var7.isAir() && !var7.getFluidState().isSource()) {
                  int var8 = var7.getMapColor(var0.dst, var6).col;
                  if (var8 == 0) {
                     var8 = 13755119;
                  }

                  var1.add(new Preview.Cell(var4, var5, var3, var8));
                  if (var1.size() >= 768) {
                     return List.copyOf(var1);
                  }
               }
            }
         }
      }

      return List.copyOf(var1);
   }

   static WindowGeometry.V vec(Vec3 var0) {
      return new WindowGeometry.V(var0.x, var0.y, var0.z);
   }

   private static final class Open {
      final PortalBridge.Aperture a;
      final ServerLevel dst;
      final BlockPos center;
      final UUID sceneId = UUID.randomUUID();
      final long openedNs = System.nanoTime();
      Vec3 previous;
      long next;
      int nextPiece;
      boolean sent;
      boolean traversed;
      boolean sceneReady;
      boolean sceneFailed;

      boolean up() {
         return this.a.source().dimension().equals(Level.OVERWORLD);
      }

      Open(PortalBridge.Aperture var1, ServerLevel var2) {
         this.a = var1;
         this.dst = var2;
         this.center = BlockPos.containing(var1.destination());
      }
   }
}
