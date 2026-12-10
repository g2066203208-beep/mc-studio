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
   static final boolean VERIFY = Boolean.getBoolean("nativecloud.detachedDestinationTest")
      || Boolean.getBoolean("nativecloud.detachedAdoptTest");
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

   DetachedDestination(Minecraft var1, ScenePackets.Piece var2, Collection<ClientboundLevelChunkWithLightPacket> var3,int width,int anchorY) {
      ClientPacketListener var4 = var1.getConnection();
      ClientLevel var5 = var1.level;
      if (var4 != null && var5 != null) {
         int negotiated=var4 instanceof PreparedPortalCapacity source?source.realwalkers$portalViewDistance():-1;
         // Reserve vanilla cache capacity while the destination is still detached. No outer
         // chunk payloads are copied here; this merely makes the slots accept live streaming.
         // Beyond our budget the preview remains usable, but adoption stays disabled.
         this.viewDistance=negotiated>=2&&negotiated<=32?negotiated:3;
         ResourceKey<net.minecraft.world.level.Level> var6 = ResourceKey.create(Registries.DIMENSION, var2.dimension());
         ResourceKey<net.minecraft.world.level.dimension.DimensionType> var7 = ResourceKey.create(Registries.DIMENSION_TYPE, var2.dimensionType());
         Reference<net.minecraft.world.level.dimension.DimensionType> var8 = var4.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE).getHolderOrThrow(var7);
         ClientLevelData var9 = var5.getLevelData();
         ClientLevelData var10 = new ClientLevelData(var9.getDifficulty(), var9.isHardcore(), var2.flat());
         this.renderer = new DetachedDestination.InactiveRenderer(var1);
         this.compiler = new SectionCompiler(var1.getBlockRenderer(), var1.getBlockEntityRenderDispatcher());

         try {
            this.level = new ClientLevel(var4, var10, var6, var8, this.viewDistance, 3, var1::getProfiler, this.renderer, false, var2.biomeSeed());
            ClientChunkCache var11 = this.level.getChunkSource();
            var11.updateViewCenter(var2.cx()+(width-1)/2, var2.cz()+(width-1)/2);
            LevelLightEngine var12 = var11.getLightEngine();
            BlockPos var13 = null;
            boolean highAltitudeReturn=Boolean.getBoolean("realwalkers.heaven.prewarmReturn")
               && var2.dimension().equals(net.minecraft.world.level.Level.OVERWORLD.location())
               && anchorY>=this.level.getMaxBuildHeight();

            for (ClientboundLevelChunkWithLightPacket var15 : var3) {
               ClientboundLevelChunkPacketData var16 = var15.getChunkData();
               LevelChunk var17 = var11.replaceWithPacketData(
                  var15.getX(), var15.getZ(), var16.getReadBuffer(), var16.getHeightmaps(), var16.getBlockEntitiesTagsConsumer(var15.getX(), var15.getZ())
               );
               if (var17 != null) {
                  ChunkPos var18 = var17.getPos();
                  ClientboundLightUpdatePacketData var19 = var15.getLightData();
                  installLight(var12, var18, LightLayer.SKY, var19.getSkyYMask(), var19.getEmptySkyYMask(), var19.getSkyUpdates());
                  installLight(var12, var18, LightLayer.BLOCK, var19.getBlockYMask(), var19.getEmptyBlockYMask(), var19.getBlockUpdates());

                  int surfaceSection=Integer.MIN_VALUE;
                  if(highAltitudeReturn){
                     for(int j=var17.getSectionsCount()-1;j>=0;j--){
                        if(!var17.getSection(j).hasOnlyAir()){
                           surfaceSection=var17.getSectionYFromSectionIndex(j);break;
                        }
                     }
                  }
                  for (int var20 = 0; var20 < var17.getSectionsCount(); var20++) {
                     int var21 = var17.getSectionYFromSectionIndex(var20);
                     SectionPos var22 = SectionPos.of(var18, var21);
                     boolean var23 = var17.getSection(var20).hasOnlyAir();
                     var12.updateSectionStatus(var22, var23);
                     if (!var23 && (Math.abs(var21 - (anchorY >> 4)) <= 1
                            ||highAltitudeReturn&&surfaceSection!=Integer.MIN_VALUE&&var21>=surfaceSection-(width==HeavenReturnWindow.VIEWPORT?0:width>2?1:2))) {
                        this.pending.add(var22);
                     }
                  }

                  var12.setLightEnabled(var18, true);
                  if (var13 == null) {
                     var13 = var18.getBlockAt(0, this.level.getSeaLevel(), 0);
                  }

                  this.installed++;
               }
            }

            LOG.info(
               "NATIVE_DETACHED built {} real chunks in {} while active world stayed {}; sample={}",
               new Object[]{
                  this.installed, this.level.dimension().location(), var5.dimension().location(), var13 == null ? "none" : this.level.getBlockState(var13)
               }
            );
            if (this.installed == width*width && var1.level == var5) {
               var12.runLightUpdates();
            } else {
               throw new IllegalStateException("Destination isolation or chunk count failed");
            }
         } catch (LinkageError | RuntimeException var24) {
            this.renderer.close();
            throw var24;
         }
      } else {
         throw new IllegalStateException("Cannot prebuild without a live client");
      }
   }

   boolean acceptsLiveViewDistance(int required){
      return required>=2&&required<=32&&viewDistance==required;
   }
   int preparedViewDistance(){return viewDistance;}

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
                     Iterator<Entry<RenderType,MeshData>> var5 = var4.renderedLayers.entrySet().iterator();

                     while (var5.hasNext()) {
                        Entry<RenderType,MeshData> var6 = var5.next();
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
            } catch (LinkageError | RuntimeException var30) {
               this.failed = true;
               LOG.warn("Detached destination 3-D mesh preparation failed", var30);
            }
         }
      }
   }

   boolean modelReady() {
      return !this.closed && !this.failed && this.pending.isEmpty() && !this.gpuMeshes.isEmpty();
   }

   // ABI retained for the recovered PreviewClient aperture renderer.
   void draw(RenderLevelStageEvent event,double dx,double dy,double dz){
      drawSubmittedLayers(event,dx,dy,dz);
   }

   int drawSubmittedLayers(RenderLevelStageEvent event,double dx,double dy,double dz){
      return drawSubmittedLayers(event,dx,dy,dz,section->true);
   }

   int drawSubmittedLayers(RenderLevelStageEvent event,double dx,double dy,double dz,java.util.function.Predicate<SectionPos> needsCarry){
      if(!modelReady())return 0;
      Vec3 camera=event.getCamera().getPosition();
      int submitted=0;
      for(Compiled mesh:gpuMeshes){
         if(!needsCarry.test(mesh.section()))continue;
         var layer=mesh.layer();
         layer.setupRenderState();
         try{
            var shader=RenderSystem.getShader();
            if(shader==null||mesh.geometry().isInvalid())continue;
            var translated=new Matrix4f(event.getModelViewMatrix()).translate(
               (float)(mesh.section().minBlockX()+dx-camera.x),
               (float)(mesh.section().minBlockY()+dy-camera.y),
               (float)(mesh.section().minBlockZ()+dz-camera.z));
            mesh.geometry().bind();
            mesh.geometry().drawWithShader(translated,event.getProjectionMatrix(),shader);
            submitted++;
         }finally{
            VertexBuffer.unbind();
            layer.clearRenderState();
         }
      }
      return submitted;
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
      if(this.closed)return;
      this.closed=true;
      for (DetachedDestination.Compiled var2 : this.gpuMeshes) {
         var2.geometry().close();
      }

      this.gpuMeshes.clear();
      this.pending.clear();
      this.renderer.close();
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
