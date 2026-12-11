package dev.cloudwindow;

import angelgate.Gate;
import dev.realwalkers.mixin.PreparedLevelRendererAccess;
import io.netty.buffer.Unpooled;
import java.util.LinkedHashMap;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut;
import net.neoforged.neoforge.client.event.RenderFrameEvent.Pre;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@EventBusSubscriber(
   modid = "realwalkers",
   value = {Dist.CLIENT}
)
public final class SceneClient {
   static final boolean DRAW_DETACHED = Boolean.getBoolean("nativecloud.detachedPreviewTest");
   private static final boolean ADOPT_DETACHED = Boolean.getBoolean("nativecloud.detachedAdoptTest");
   private static final Logger LOG = LoggerFactory.getLogger("native_cloud_scene");
   private static SceneClient.Stage stage;
   private static final RemoteSceneStore<DetachedDestination> REMOTE = new RemoteSceneStore<>(2, 12000000000L, DetachedDestination::close);
   private static SceneClient.Arrival arrival;
   private static SceneClient.Carry carry;

   public static ClientLevel adoptPreparedLevel(
      ClientPacketListener var0, ResourceKey<Level> var1, Holder<DimensionType> var2, LevelRenderer var3, int var4, boolean var5, long var6
   ) {
      return null;
   }

   public static ClientLevel adoptPreparedLevel(
      ClientPacketListener var0, ResourceKey<Level> var1, Holder<DimensionType> var2, LevelRenderer var3, int var4, int var5, boolean var6, long var7
   ) {
      SceneClient.Stage var9 = stage;
      Minecraft var10 = Minecraft.getInstance();
      if (!ADOPT_DETACHED
         || var6
         || var9 == null
         || !var9.acknowledged
         || var9.detached == null
         || !var9.detached.modelReady()
         || var10.getConnection() != var0
         || var9.connection != var0
         || var10.level != var9.source
         || !var9.dimension.equals(var1.location())
         || var9.metadata.biomeSeed() != var7
         || !var2.unwrapKey().map(var1x -> var1x.location().equals(var9.metadata.dimensionType())).orElse(false)
         || System.nanoTime() - var9.created > 20000000000L) {
         return null;
      } else if (!var9.detached.acceptsLiveViewDistance(var4)) {
         LOG.info("NATIVE_SCENE adoption left to vanilla: prepared view radius {} != negotiated {}", var9.detached.preparedViewDistance(), var4);
         return null;
      } else {
         ClientLevel var11 = var9.detached.level;
         if (var11 instanceof PreparedLevelRendererAccess var12) {
            var12.realwalkers$attachLiveRenderer(var3);
            var11.setServerSimulationDistance(var5);
            var9.adopted = true;
            armPreparedArrival(var9);
            LOG.info("NATIVE_SCENE reused detached world during authoritative transition to {} radius={}", var9.dimension, var4);
            return var11;
         } else {
            return null;
         }
      }
   }

   public static boolean hasPreparedPortalDestination(Minecraft var0, ClientLevel var1) {
      SceneClient.Carry var2 = carry;
      SceneClient.Stage var3 = stage;
      return ADOPT_DETACHED
         && var1 != null
         && var0.level != null
         && var0.level != var1
         && var3 != null
         && var3.adopted
         && var3.acknowledged
         && var2 != null
         && var3.detached == var2.scene
         && var2.scene.level == var1
         && var2.scene.modelReady()
         && !var2.lease.expired(System.nanoTime());
   }

   public static void logDeferredPortalScreen(ClientLevel var0) {
      LOG.info("NATIVE_SCENE deferred only the synchronous source-world frame for {}", var0.dimension().location());
   }

   private static void armPreparedArrival(SceneClient.Stage var0) {
      if (var0.detached != null && (carry == null || carry.scene != var0.detached)) {
         releaseCarry();
         ClientboundLevelChunkWithLightPacket var1 = var0.pieces.values().iterator().next();
         carry = new SceneClient.Carry(var0.detached, var0.metadata.anchorY(), var1.getX(), var1.getZ());
         arrival = new SceneClient.Arrival(var0.dimension, carry.armedAt, carry.paneCx, carry.paneCz);
      }
   }

   static DetachedDestination preparedFor(Preview var0) {
      SceneClient.Stage var1 = stage;
      if (DRAW_DETACHED && var1 != null && var1.detached != null && var1.detached.modelReady()) {
         ResourceLocation var2 = var0.upward() ? Gate.HEAVEN.location() : Level.OVERWORLD.location();
         return var1.dimension.equals(var2) ? var1.detached : null;
      } else {
         return null;
      }
   }

   static boolean receive(ScenePackets.Piece var0) {
      Minecraft var1 = Minecraft.getInstance();
      ClientLevel var2 = var1.level;
      ClientPacketListener var3 = var1.getConnection();
      if (var2 != null && var3 != null && !var2.dimension().location().equals(var0.dimension())) {
         if (stage == null || stage.source != var2 || stage.connection != var3 || !stage.gate.equals(var0.gate())) {
            if (stage != null) {
               stage.retire(System.nanoTime());
            }

            stage = new SceneClient.Stage(var0, var2, var3);
         }

         if (stage.dimension.equals(var0.dimension())
            && stage.metadata.dimensionType().equals(var0.dimensionType())
            && stage.metadata.biomeSeed() == var0.biomeSeed()
            && stage.metadata.anchorY() == var0.anchorY()
            && stage.metadata.flat() == var0.flat()
            && !stage.acknowledged) {
            ClientLevel var4 = Minecraft.getInstance().level;
            if (var4 == null) {
               return false;
            } else {
               long var5 = ChunkPos.asLong(var0.cx(), var0.cz());
               if (stage.containsChunk(var0.cx(), var0.cz()) && !stage.pieces.containsKey(Long.valueOf(var5))) {
                  RegistryFriendlyByteBuf var7 = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(var0.payload()), var4.registryAccess());

                  try {
                     ClientboundLevelChunkWithLightPacket var8 = (ClientboundLevelChunkWithLightPacket)ClientboundLevelChunkWithLightPacket.STREAM_CODEC
                        .decode(var7);
                     if (var8.getX() != var0.cx() || var8.getZ() != var0.cz() || var7.isReadable()) {
                        return false;
                     }

                     stage.pieces.put(Long.valueOf(var5), var8);
                     if (DetachedDestination.VERIFY) {
                        stage.payloads.put(Long.valueOf(var5), var0.payload());
                     }
                  } catch (RuntimeException var15) {
                     LOG.warn("Failed to stage a destination chunk; not acknowledging this scene", var15);
                     return false;
                  } finally {
                     var7.release();
                  }

                  if (stage.pieces.size() != 4) {
                     return false;
                  } else if (DetachedDestination.VERIFY) {
                     try {
                        stage.detached = REMOTE.takeMatching(stage.address, stage.connection, stage.stamp(), stage.payloads, System.nanoTime());
                        if (stage.detached == null) {
                           stage.detached = new DetachedDestination(Minecraft.getInstance(), stage.metadata, stage.pieces.values());
                        } else {
                           LOG.info(
                              "NATIVE_SCENE retained detached window reused for {} at chunk {},{} y={} (fresh payload match)",
                              new Object[]{stage.dimension, stage.metadata.cx(), stage.metadata.cz(), stage.metadata.anchorY()}
                           );
                        }

                        return false;
                     } catch (RuntimeException | LinkageError var14) {
                        LOG.error("Detached destination did not prepare", var14);
                        return false;
                     }
                  } else {
                     stage.acknowledged = true;
                     LOG.info("NATIVE_SCENE client prepared {} chunks for {}", stage.pieces.size(), stage.dimension);
                     return true;
                  }
               } else {
                  return false;
               }
            }
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   @SubscribeEvent
   public static void unload(LoggingOut var0) {
      if (stage != null) {
         stage.dispose();
      }

      stage = null;
      REMOTE.clear();
      arrival = null;
      releaseCarry();
   }

   @SubscribeEvent
   public static void prepareFrame(Pre var0) {
      REMOTE.expire(System.nanoTime());
      if (carry != null) {
         if (carry.lease.expired(System.nanoTime())) {
            releaseCarry();
         } else {
            carry.lease.beginFrame();
         }
      }

      SceneClient.Stage var1 = stage;
      if (var1 != null) {
         if (System.nanoTime() - var1.created > 20000000000L) {
            stage = null;
            var1.retire(System.nanoTime());
         } else {
            if (var1.detached != null) {
               var1.detached.prepareNextMesh();
               if (!var1.acknowledged && var1.detached.modelReady()) {
                  var1.acknowledged = true;
                  PacketDistributor.sendToServer(new ScenePackets.Ready(var1.gate), new CustomPacketPayload[0]);
                  LOG.info("NATIVE_SCENE acknowledged detached 3-D model scene for {}", var1.dimension);
               }
            }

            Minecraft var2 = Minecraft.getInstance();
            if (DRAW_DETACHED && var1.detached != null && !var2.getMainRenderTarget().isStencilEnabled()) {
               var2.getMainRenderTarget().enableStencil();
            }

            ClientPacketListener var3 = var2.getConnection();
            if (var1.acknowledged
               && var2.level != null
               && var2.player != null
               && var3 != null
               && var3.getLevel() == var2.level
               && var2.level.dimension().location().equals(var1.dimension)) {
               stage = null;
               if (var1.adopted && var1.detached != null) {
                  armPreparedArrival(var1);
                  var1.detached = null;
               } else {
                  var1.dispose();
               }

               int var4 = 0;
               int var5 = 0;

               for (ClientboundLevelChunkWithLightPacket var7 : var1.pieces.values()) {
                  try {
                     if (var2.level.getChunkSource().getChunk(var7.getX(), var7.getZ(), ChunkStatus.FULL, false) != null) {
                        var5++;
                     } else {
                        var3.handleLevelChunkWithLight(var7);
                        var4++;
                     }
                  } catch (RuntimeException var9) {
                     LOG.warn("Destination chunk preparation could not be applied; vanilla chunk streaming remains active", var9);
                  }
               }

               LOG.info("NATIVE_SCENE injected {} preloaded chunks before rendering {} ({} already live)", new Object[]{var4, var1.dimension, var5});
            }
         }
      }
   }

   private static void releaseCarry() {
      if (carry != null) {
         carry.scene.close();
         carry = null;
      }
   }

   @SubscribeEvent
   public static void drawPrebuiltArrival(RenderLevelStageEvent var0) {
      if (var0.getStage() == net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
         SceneClient.Carry var1 = carry;
         if (var1 != null) {
            Minecraft var2 = Minecraft.getInstance();
            if (var2.level == var1.scene.level && var2.player != null && var2.player.level() == var2.level) {
               Vec3 var3 = var0.getCamera().getPosition();
               int var4 = (int)Math.floor(var3.x) >> 4;
               int var5 = (int)Math.floor(var3.z) >> 4;
               if (var4 >= var1.paneCx
                  && var4 <= var1.paneCx + 1
                  && var5 >= var1.paneCz
                  && var5 <= var1.paneCz + 1
                  && !(Math.abs(var3.y - (double)var1.anchorY) > 8.0)) {
                  long var6 = System.nanoTime();
                  if (var1.lease.expired(var6)) {
                     releaseCarry();
                  } else {
                     var1.lease.arrivedFrame(var6);
                     if (!(var2.screen instanceof ReceivingLevelScreen)
                        && var2.levelRenderer.countRenderedSections() > 0
                        && var2.levelRenderer.isSectionCompiled(var2.player.blockPosition())) {
                        releaseCarry();
                     } else {
                        try {
                           int var8 = var1.scene.drawSubmittedLayers(var0, 0.0, 0.0, 0.0);
                           var1.lease.submittedDestinationLayers(var8);
                           if (var8 > 0 && !var1.reportedFirstDraw) {
                              var1.reportedFirstDraw = true;
                              LOG.info(
                                 "NATIVE_SCENE submitted {} prebuilt destination layers on first eligible render for {}",
                                 var8,
                                 var2.level.dimension().location()
                              );
                           }
                        } catch (LinkageError | RuntimeException var9) {
                           LOG.warn("NATIVE_SCENE destination render did not complete; retaining vanilla loading flow", var9);
                           releaseCarry();
                        }
                     }
                  }
               }
            }
         }
      }
   }

   @SubscribeEvent
   public static void finishReadyScreen(net.neoforged.neoforge.client.event.ScreenEvent.Render.Pre var0) {
      SceneClient.Arrival var1 = arrival;
      SceneClient.Carry var2 = carry;
      if (var1 != null && var2 != null && var0.getScreen() instanceof ReceivingLevelScreen) {
         Minecraft var3 = Minecraft.getInstance();
         LocalPlayer var4 = var3.player;
         long var5 = System.nanoTime();
         if (var2.lease.expired(var5)) {
            arrival = null;
         } else if (var3.level == var2.scene.level
            && var4 != null
            && var4.level() == var3.level
            && var1.dimension().equals(var3.level.dimension().location())
            && var2.lease.hasDestinationFrame()) {
            BlockPos var7 = var4.blockPosition();
            int var8 = var7.getX() >> 4;
            int var9 = var7.getZ() >> 4;
            if (var8 >= var1.paneCx()
               && var8 <= var1.paneCx() + 1
               && var9 >= var1.paneCz()
               && var9 <= var1.paneCz() + 1
               && var3.level.getChunkSource().getChunk(var8, var9, ChunkStatus.FULL, false) != null) {
               arrival = null;
               var0.setCanceled(true);
               var3.setScreen(null);
               LOG.info("NATIVE_SCENE destination frame submitted before loading UI: {} ms, prebuilt draw=true", (var5 - var1.start()) / 1000000L);
            }
         }
      }
   }

   private static record Arrival(ResourceLocation dimension, long start, int paneCx, int paneCz) {
   }

   private static final class Carry {
      final DetachedDestination scene;
      final int anchorY;
      final int paneCx;
      final int paneCz;
      final long armedAt = System.nanoTime();
      final RenderHandoffLease lease = new RenderHandoffLease(this.armedAt);
      boolean reportedFirstDraw;

      Carry(DetachedDestination var1, int var2, int var3, int var4) {
         this.scene = var1;
         this.anchorY = var2;
         this.paneCx = var3;
         this.paneCz = var4;
      }
   }

   private static final class Stage {
      final UUID gate;
      final ResourceLocation dimension;
      final ScenePackets.Piece metadata;
      final ClientLevel source;
      final ClientPacketListener connection;
      final RemoteSceneStore.Address address;
      final LinkedHashMap<Long, byte[]> payloads = new LinkedHashMap<>();
      final long created = System.nanoTime();
      final LinkedHashMap<Long, ClientboundLevelChunkWithLightPacket> pieces = new LinkedHashMap<>();
      DetachedDestination detached;
      boolean acknowledged;
      boolean adopted;

      Stage(ScenePackets.Piece var1, ClientLevel var2, ClientPacketListener var3) {
         this.source = var2;
         this.connection = var3;
         this.gate = var1.gate();
         this.dimension = var1.dimension();
         this.metadata = var1;
         this.address = new RemoteSceneStore.Address(this.dimension.toString(), var1.cx(), var1.cz(), var1.anchorY());
      }

      boolean containsChunk(int var1, int var2) {
         return ((long)var1 == (long)this.metadata.cx() || (long)var1 == (long)this.metadata.cx() + 1L)
            && ((long)var2 == (long)this.metadata.cz() || (long)var2 == (long)this.metadata.cz() + 1L);
      }

      RemoteSceneStore.Stamp stamp() {
         int var1 = this.connection instanceof PreparedPortalCapacity var2 ? var2.realwalkers$portalViewDistance() : -1;
         return new RemoteSceneStore.Stamp(this.metadata.dimensionType().toString(), this.metadata.biomeSeed(), this.metadata.flat(), var1);
      }

      void retire(long var1) {
         if (this.detached != null
            && !this.adopted
            && this.payloads.size() == 4
            && this.detached.modelReady()
            && (SceneClient.carry == null || SceneClient.carry.scene != this.detached)) {
            RemoteSceneStore.Stamp var3 = this.stamp();
            if (this.detached.acceptsLiveViewDistance(var3.viewDistance())) {
               SceneClient.REMOTE.retain(this.address, this.connection, var3, this.payloads, this.detached, var1);
               this.detached = null;
            }
         }

         this.dispose();
      }

      void dispose() {
         if (this.detached != null) {
            if (SceneClient.carry == null || SceneClient.carry.scene != this.detached) {
               this.detached.close();
            }

            this.detached = null;
         }
      }
   }
}
