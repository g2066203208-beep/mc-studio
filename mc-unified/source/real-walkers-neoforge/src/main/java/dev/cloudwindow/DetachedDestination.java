package dev.cloudwindow;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.blaze3d.vertex.VertexBuffer.Usage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientLevel.ClientLevelData;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.client.renderer.chunk.RenderRegionCache;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.chunk.SectionCompiler.Results;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Holder.Reference;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class DetachedDestination implements AutoCloseable {
   private static final Logger LOG = LoggerFactory.getLogger("native_cloud_detached");
   static final boolean VERIFY = Boolean.getBoolean("nativecloud.detachedDestinationTest") || Boolean.getBoolean("nativecloud.detachedAdoptTest");
   final ClientLevel level;
   private final LevelRenderer renderer;
   private final SectionCompiler compiler;
   private final RenderRegionCache regions = new RenderRegionCache();
   private final ArrayDeque<SectionPos> pending = new ArrayDeque<>();
   private final ArrayList<DetachedDestination.Compiled> gpuMeshes = new ArrayList<>();
   private boolean failed;
   private int installed;
   private final int viewDistance;
   private boolean closed;

   DetachedDestination(Minecraft var1, ScenePackets.Piece var2, Collection<ClientboundLevelChunkWithLightPacket> var3) {
      ClientPacketListener var4 = var1.getConnection();
      ClientLevel var5 = var1.level;
      if (var4 != null && var5 != null) {
         int var6 = var4 instanceof PreparedPortalCapacity var7 ? var7.realwalkers$portalViewDistance() : -1;
         this.viewDistance = var6 >= 2 && var6 <= 32 ? var6 : 3;
         ResourceKey var28 = ResourceKey.create(Registries.DIMENSION, var2.dimension());
         ResourceKey var8 = ResourceKey.create(Registries.DIMENSION_TYPE, var2.dimensionType());
         Reference var9 = var4.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE).getHolderOrThrow(var8);
         ClientLevelData var10 = var5.getLevelData();
         ClientLevelData var11 = new ClientLevelData(var10.getDifficulty(), var10.isHardcore(), var2.flat());
         this.renderer = new DetachedDestination.InactiveRenderer(var1);
         this.compiler = new SectionCompiler(var1.getBlockRenderer(), var1.getBlockEntityRenderDispatcher());

         try {
            this.level = new ClientLevel(var4, var11, var28, var9, this.viewDistance, 3, var1::getProfiler, this.renderer, false, var2.biomeSeed());
            ClientChunkCache var12 = this.level.getChunkSource();
            var12.updateViewCenter(var2.cx(), var2.cz());
            LevelLightEngine var13 = var12.getLightEngine();
            BlockPos var14 = null;
            boolean var15 = Boolean.getBoolean("realwalkers.heaven.prewarmReturn")
               && var2.dimension().equals(Level.OVERWORLD.location())
               && var2.anchorY() >= this.level.getMaxBuildHeight();

            for (ClientboundLevelChunkWithLightPacket var17 : var3) {
               ClientboundLevelChunkPacketData var18 = var17.getChunkData();
               LevelChunk var19 = var12.replaceWithPacketData(
                  var17.getX(), var17.getZ(), var18.getReadBuffer(), var18.getHeightmaps(), var18.getBlockEntitiesTagsConsumer(var17.getX(), var17.getZ())
               );
               if (var19 != null) {
                  ChunkPos var20 = var19.getPos();
                  ClientboundLightUpdatePacketData var21 = var17.getLightData();
                  installLight(var13, var20, LightLayer.SKY, var21.getSkyYMask(), var21.getEmptySkyYMask(), var21.getSkyUpdates());
                  installLight(var13, var20, LightLayer.BLOCK, var21.getBlockYMask(), var21.getEmptyBlockYMask(), var21.getBlockUpdates());
                  int var22 = Integer.MIN_VALUE;
                  if (var15) {
                     for (int var23 = var19.getSectionsCount() - 1; var23 >= 0; var23--) {
                        if (!var19.getSection(var23).hasOnlyAir()) {
                           var22 = var19.getSectionYFromSectionIndex(var23);
                           break;
                        }
                     }
                  }

                  for (int var29 = 0; var29 < var19.getSectionsCount(); var29++) {
                     int var24 = var19.getSectionYFromSectionIndex(var29);
                     SectionPos var25 = SectionPos.of(var20, var24);
                     boolean var26 = var19.getSection(var29).hasOnlyAir();
                     var13.updateSectionStatus(var25, var26);
                     if (!var26 && (Math.abs(var24 - (var2.anchorY() >> 4)) <= 1 || var15 && var22 != Integer.MIN_VALUE && var24 >= var22 - 2)) {
                        this.pending.add(var25);
                     }
                  }

                  var13.setLightEnabled(var20, true);
                  if (var14 == null) {
                     var14 = var20.getBlockAt(0, this.level.getSeaLevel(), 0);
                  }

                  this.installed++;
               }
            }

            LOG.info(
               "NATIVE_DETACHED built {} real chunks in {} while active world stayed {}; sample={}",
               new Object[]{
                  this.installed, this.level.dimension().location(), var5.dimension().location(), var14 == null ? "none" : this.level.getBlockState(var14)
               }
            );
            if (this.installed == 4 && var1.level == var5) {
               var13.runLightUpdates();
            } else {
               throw new IllegalStateException("Destination isolation or chunk count failed");
            }
         } catch (RuntimeException | LinkageError var27) {
            this.renderer.close();
            throw var27;
         }
      } else {
         throw new IllegalStateException("Cannot prebuild without a live client");
      }
   }

   boolean acceptsLiveViewDistance(int var1) {
      return var1 >= 2 && var1 <= 32 && this.viewDistance == var1;
   }

   int preparedViewDistance() {
      return this.viewDistance;
   }

   void prepareNextMesh() {
      if (!this.pending.isEmpty() && !this.failed) {
         SectionPos var1 = this.pending.removeFirst();
         RenderChunkRegion var2 = this.regions.createRegion(this.level, var1);
         if (var2 != null) {
            try {
               SectionBufferBuilderPack var3 = new SectionBufferBuilderPack();

               try {
                  Results var4 = this.compiler.compile(var1, var2, VertexSorting.DISTANCE_TO_ORIGIN, var3);

                  try {
                     Iterator var5 = var4.renderedLayers.entrySet().iterator();

                     while (var5.hasNext()) {
                        Entry var6 = (Entry)var5.next();
                        RenderType var7 = (RenderType)var6.getKey();
                        MeshData var8 = (MeshData)var6.getValue();
                        VertexBuffer var9 = new VertexBuffer(Usage.STATIC);
                        var5.remove();

                        try {
                           var9.bind();
                           var9.upload(var8);
                           this.gpuMeshes.add(new DetachedDestination.Compiled(var1, var7, var9));
                        } catch (RuntimeException var26) {
                           var9.close();
                           throw var26;
                        } finally {
                           VertexBuffer.unbind();
                        }
                     }
                  } finally {
                     var4.release();
                  }

                  if (this.pending.isEmpty()) {
                     LOG.info("NATIVE_DETACHED uploaded {} genuine 3D layer meshes for {}", this.gpuMeshes.size(), this.level.dimension().location());
                  }
               } catch (Throwable var29) {
                  try {
                     var3.close();
                  } catch (Throwable var25) {
                     var29.addSuppressed(var25);
                  }

                  throw var29;
               }

               var3.close();
            } catch (RuntimeException | LinkageError var30) {
               this.failed = true;
               LOG.warn("Detached destination 3-D mesh preparation failed", var30);
            }
         }
      }
   }

   boolean modelReady() {
      return !this.closed && !this.failed && this.pending.isEmpty() && !this.gpuMeshes.isEmpty();
   }

   void draw(RenderLevelStageEvent var1, double var2, double var4, double var6) {
      this.drawSubmittedLayers(var1, var2, var4, var6);
   }

   int drawSubmittedLayers(RenderLevelStageEvent var1, double var2, double var4, double var6) {
      if (!this.modelReady()) {
         return 0;
      } else {
         Vec3 var8 = var1.getCamera().getPosition();
         int var9 = 0;

         for (DetachedDestination.Compiled var11 : this.gpuMeshes) {
            RenderType var12 = var11.layer();
            var12.setupRenderState();

            try {
               ShaderInstance var13 = RenderSystem.getShader();
               if (var13 != null && !var11.geometry().isInvalid()) {
                  Matrix4f var14 = new Matrix4f(var1.getModelViewMatrix())
                     .translate(
                        (float)((double)var11.section().minBlockX() + var2 - var8.x),
                        (float)((double)var11.section().minBlockY() + var4 - var8.y),
                        (float)((double)var11.section().minBlockZ() + var6 - var8.z)
                     );
                  var11.geometry().bind();
                  var11.geometry().drawWithShader(var14, var1.getProjectionMatrix(), var13);
                  var9++;
               }
            } finally {
               VertexBuffer.unbind();
               var12.clearRenderState();
            }
         }

         return var9;
      }
   }

   private static void installLight(LevelLightEngine var0, ChunkPos var1, LightLayer var2, BitSet var3, BitSet var4, List<byte[]> var5) {
      int var6 = 0;

      for (int var7 = 0; var7 < var0.getLightSectionCount(); var7++) {
         if (var3.get(var7) || var4.get(var7)) {
            SectionPos var8 = SectionPos.of(var1, var0.getMinLightSection() + var7);
            var0.queueSectionData(var2, var8, var3.get(var7) ? new DataLayer((byte[])((byte[])var5.get(var6++)).clone()) : new DataLayer());
         }
      }
   }

   @Override
   public void close() {
      if (!this.closed) {
         this.closed = true;

         for (DetachedDestination.Compiled var2 : this.gpuMeshes) {
            var2.geometry().close();
         }

         this.gpuMeshes.clear();
         this.pending.clear();
         this.renderer.close();
      }
   }

   private static record Compiled(SectionPos section, RenderType layer, VertexBuffer geometry) {
   }

   private static final class InactiveRenderer extends LevelRenderer {
      InactiveRenderer(Minecraft var1) {
         super(var1, var1.getEntityRenderDispatcher(), var1.getBlockEntityRenderDispatcher(), var1.renderBuffers());
      }

      public void onChunkLoaded(ChunkPos var1) {
      }

      public void setSectionDirty(int var1, int var2, int var3) {
      }

      public void setSectionDirtyWithNeighbors(int var1, int var2, int var3) {
      }
   }
}
