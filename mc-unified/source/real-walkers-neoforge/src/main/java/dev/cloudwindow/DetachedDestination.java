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
   private final java.util.UUID cloudScene;
   // Separate from the source camera's lightmap, not a full Iris destination pass.
   private static final boolean DEFERRED_TARGET_LIGHT=Boolean.getBoolean("nativecloud.portalDeferredTargetLightQa");
   private static net.minecraft.client.renderer.LightTexture deferredTexture;
   private static ClientLevel deferredLightWorld;
   private static long deferredLightTick=Long.MIN_VALUE;
   private static boolean deferredLightLogged;
   private boolean bindDeferredLight;

   static void releaseDeferredLight(){
      if(deferredTexture!=null)deferredTexture.close();
      deferredTexture=null;
      deferredLightWorld=null;
      deferredLightTick=Long.MIN_VALUE;
      deferredLightLogged=false;
   }

   int drawAfterSourceComposite(RenderLevelStageEvent event,double dx,double dy,double dz){
      if(!DEFERRED_TARGET_LIGHT)return drawSubmittedLayers(event,dx,dy,dz);
      var mc=Minecraft.getInstance();
      var sky=PortalCloudAtmosphereQa.get(cloudScene,level.dimension().location());
      if(mc.level==null||mc.player==null||sky==null)return drawSubmittedLayers(event,dx,dy,dz);
      if(deferredTexture==null)deferredTexture=new net.minecraft.client.renderer.LightTexture(mc.gameRenderer,mc);
      var source=mc.level;
      int savedLight=RenderSystem.getShaderTexture(2);
      int savedActive=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE);
      int savedBound=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);
      try{
         if(deferredLightWorld!=level||deferredLightTick!=sky.tick()){
            level.setDayTime(sky.daylight());
            level.setRainLevel(sky.rain());
            level.setThunderLevel(sky.thunder());
            // LightTexture reads Minecraft.level synchronously; restore before any draw.
            mc.level=level;
            try{
               deferredTexture.tick();
               deferredTexture.updateLightTexture(1f);
            }finally{mc.level=source;}
            deferredLightWorld=level;
            deferredLightTick=sky.tick();
         }
         bindDeferredLight=true;
         if(!deferredLightLogged){
            LOG.info("PORTAL_DEFERRED_TARGET_LIGHT source={} target={} daylight={} rain={}",
               source.dimension().location(),level.dimension().location(),sky.daylight(),sky.rain());
            deferredLightLogged=true;
         }
         return drawSubmittedLayers(event,dx,dy,dz);
      }finally{
         bindDeferredLight=false;
         RenderSystem.setShaderTexture(2,savedLight);
         com.mojang.blaze3d.platform.GlStateManager._activeTexture(savedActive);
         com.mojang.blaze3d.platform.GlStateManager._bindTexture(savedBound);
      }
   }

   private boolean firstCloudDraw;
   private PortalCloudSheetQa cloudSheet;
   private static final String CLOUD_TEST_OFF = System.getProperty("nativecloud.cloudQaOffFile");
   private long cloudTestCheck;
   private boolean cloudTestOff;
   private boolean cloudSuppressedForComparison() {
      if(CLOUD_TEST_OFF==null)return false;
      long now=System.nanoTime();
      if(now-cloudTestCheck>=200_000_000L){
         cloudTestOff=java.nio.file.Files.exists(java.nio.file.Path.of(CLOUD_TEST_OFF));
         cloudTestCheck=now;
      }
      return cloudTestOff;
   }
   private final SectionCompiler compiler;
   private final RenderRegionCache regions = new RenderRegionCache();
   private final ArrayDeque<SectionPos> pending = new ArrayDeque<>();
   private final ArrayList<DetachedDestination.Compiled> gpuMeshes = new ArrayList<>();
   private boolean failed;
   private boolean firstModelReady;
   private final java.util.LinkedHashSet<SectionPos> dirtyLive=new java.util.LinkedHashSet<>();
   private int installed;
   private final java.util.ArrayList<ChunkPos> installedNativeChunks=new java.util.ArrayList<>();
   private final int viewDistance;
   private final int surfaceAnchorY;
   private boolean previewFogReported;
   private static final boolean TERRAIN_SAMPLE = Boolean.getBoolean("nativecloud.wideTargetTerrainSampleQa");
   private int previewDepthQuery, previewStencilQuery;
   private boolean previewTerrainReported;
   private boolean closed;
   private static final boolean PROGRESSIVE_APERTURE = Boolean.getBoolean("nativecloud.progressiveApertureQa");
   private final boolean reuseCompileBuffers;
   private SectionBufferBuilderPack compileBuffers;
   private int packAllocations, compiledSections;

   DetachedDestination(Minecraft var1, ScenePackets.Piece var2, Collection<ClientboundLevelChunkWithLightPacket> var3,int width,int anchorY) {
      this.cloudScene=var2.gate();
      this.surfaceAnchorY=anchorY;
      this.reuseCompileBuffers=width>=HeavenReturnWindow.VIEWPORT;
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
                            ||highAltitudeReturn&&surfaceSection!=Integer.MIN_VALUE&&var21>=surfaceSection-(width>=HeavenReturnWindow.VIEWPORT?0:width>2?1:2))) {
                        this.pending.add(var22);
                     }
                  }

                  var12.setLightEnabled(var18, true);
                  if (var13 == null) {
                     var13 = var18.getBlockAt(0, this.level.getSeaLevel(), 0);
                  }

                  this.installedNativeChunks.add(var18);
                  this.installed++;
               }
            }

            if(PROGRESSIVE_APERTURE){
               // Real chunks already arrived. Build the columns in front of this opening
               // before distant land, without declaring the whole destination ready.
               int cx=var2.cx()+(width-1)/2, cz=var2.cz()+(width-1)/2;
               var ordered=new java.util.ArrayList<>(pending);
               ordered.sort(java.util.Comparator.comparingInt(section->
                  Math.max(Math.abs(section.x()-cx),Math.abs(section.z()-cz))));
               pending.clear();
               pending.addAll(ordered);
               LOG.info("NATIVE_PORTAL_MESH_QUEUE destination={} installed={} sections={}",level.dimension().location(),installed,pending.size());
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
            if(cloudSheet!=null)cloudSheet.close();
      this.renderer.close();
            throw var24;
         }
      } else {
         throw new IllegalStateException("Cannot prebuild without a live client");
      }
   }

   void registerSodiumDestinationChunks(){
      // These packets were applied to the detached ClientLevel and its native
      // light engine, not through the active world's packet listener. Admit
      // the exact installed columns before constructing the target renderer.
      var tracker=net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkTrackerHolder.get(level);
      int minX=installedNativeChunks.stream().mapToInt(c->c.x).min().orElse(0);
      int maxX=installedNativeChunks.stream().mapToInt(c->c.x).max().orElse(0);
      int minZ=installedNativeChunks.stream().mapToInt(c->c.z).min().orElse(0);
      int maxZ=installedNativeChunks.stream().mapToInt(c->c.z).max().orElse(0);
      tracker.updateMapCenter(minX+(maxX-minX)/2,minZ+(maxZ-minZ)/2);
      tracker.updateLoadDistance(viewDistance);
      int before=tracker.getReadyChunks().size();
      for(var packed:installedNativeChunks)
         tracker.onChunkStatusAdded(packed.x,packed.z,net.caffeinemc.mods.sodium.client.render.chunk.map.ChunkStatus.FLAG_ALL);
      LOG.info("PORTAL_NATIVE_TRACKER world={} actualPackets={} readyBefore={} readyAfter={}",
         level.dimension().location(),installedNativeChunks.size(),before,tracker.getReadyChunks().size());
   }

   boolean acceptsLiveViewDistance(int required){
      return required>=2&&required<=32&&viewDistance==required;
   }
   int preparedViewDistance(){return viewDistance;}

   private SectionBufferBuilderPack newCompileBuffers() {
      packAllocations++;
      return new SectionBufferBuilderPack();
   }

   private void closeCompileBuffers() {
      if(compileBuffers!=null){compileBuffers.close();compileBuffers=null;}
   }

   void prepareNextMeshes(int count,long cutoffNs) {
      for(int n=0;n<count;n++){
         if(failed||closed||(pending.isEmpty()&&dirtyLive.isEmpty())||
               (n>0&&System.nanoTime()>=cutoffNs))return;
         prepareNextMesh();
      }
   }

   void prepareNextMesh() {
      if(this.failed||this.closed)return;
      boolean refresh=this.pending.isEmpty();
      if(refresh&&dirtyLive.isEmpty())return;
      SectionPos section=refresh?dirtyLive.removeFirst():this.pending.removeFirst();
      try {
         RenderChunkRegion region=(refresh?new RenderRegionCache():this.regions).createRegion(this.level,section);
         java.util.List<Compiled> toReplace=refresh?gpuMeshes.stream().filter(m->m.section().equals(section)).toList():java.util.List.of();
         if(region!=null) {
            if(reuseCompileBuffers){
               if(compileBuffers==null)compileBuffers=newCompileBuffers();
               // Upload consumes the MeshData on the render thread. Results.release
               // closes all unsubmitted meshes before the builders can be reused.
               compileSection(section,region,compileBuffers);
               compileBuffers.clearAll();
            }else{
               try(SectionBufferBuilderPack scoped=newCompileBuffers()){
                  compileSection(section,region,scoped);
               }
            }
            compiledSections++;
            if(PROGRESSIVE_APERTURE && (compiledSections==1 || compiledSections%32==0))
               LOG.info("NATIVE_PORTAL_MESH_PROGRESS destination={} compiled={} pending={} layers={}",
                  level.dimension().location(),compiledSections,pending.size(),gpuMeshes.size());
         }
         if(refresh){
            gpuMeshes.removeAll(toReplace);
            toReplace.forEach(m->m.geometry().close());
            if(dirtyLive.isEmpty())closeCompileBuffers();
            LOG.info("PORTAL_LIVE_BLOCK rebuilt visible section={} while detached",section);
         }else if(this.pending.isEmpty()) {
            firstModelReady=true;
            closeCompileBuffers();
            LOG.info("NATIVE_DETACHED uploaded {} genuine 3D layer meshes for {}",gpuMeshes.size(),level.dimension().location());
            if(reuseCompileBuffers)LOG.info("NATIVE_DETACHED compile packs={} sections={}",packAllocations,compiledSections);
         }
      } catch (LinkageError | RuntimeException failure) {
         this.failed=true;
         try { closeCompileBuffers(); } catch (RuntimeException closeFailure) { failure.addSuppressed(closeFailure); }
         LOG.warn("Detached destination 3-D mesh preparation failed",failure);
      }
   }

   private void compileSection(SectionPos section,RenderChunkRegion region,SectionBufferBuilderPack buffers) {
      Results result=compiler.compile(section,region,VertexSorting.DISTANCE_TO_ORIGIN,buffers);
      try {
         Iterator<Entry<RenderType,MeshData>> it=result.renderedLayers.entrySet().iterator();
         while(it.hasNext()){
            Entry<RenderType,MeshData> next=it.next();
            RenderType layer=next.getKey();
            MeshData mesh=next.getValue();
            // Keep ownership in Results if allocating the VertexBuffer fails.
            VertexBuffer gpu=new VertexBuffer(Usage.STATIC);
            it.remove();
            boolean delegated=false;
            try {
               gpu.bind();
               // VertexBuffer.upload owns and closes the MeshData, including on exception.
               delegated=true;
               gpu.upload(mesh);
               gpuMeshes.add(new Compiled(section,layer,gpu));
            } catch(RuntimeException | LinkageError failure) {
               gpu.close();
               throw failure;
            } finally {
               if(!delegated)mesh.close();
               VertexBuffer.unbind();
            }
         }
      } finally {result.release();}
   }

   boolean liveBlock(BlockPos pos,net.minecraft.world.level.block.state.BlockState state){
      if(!modelReady()||!level.hasChunkAt(pos)||Math.abs((pos.getY()>>4)-(surfaceAnchorY>>4))>1)return false;
      var center=SectionPos.of(pos);
      if(dirtyLive.size()>128||!level.setBlock(pos,state,net.minecraft.world.level.block.Block.UPDATE_CLIENTS))return false;
      dirtyLive.add(center);
      for(var direction:net.minecraft.core.Direction.values()){
         BlockPos neighbor=pos.relative(direction);
         SectionPos section=SectionPos.of(neighbor);
         if(!section.equals(center)&&level.hasChunkAt(neighbor)&&Math.abs(section.y()-(surfaceAnchorY>>4))<=1)dirtyLive.add(section);
      }
      return true;
   }

   boolean modelReady() {
      return !this.closed && !this.failed && firstModelReady && !this.gpuMeshes.isEmpty();
   }

   boolean previewReady() {
      return modelReady() || (PROGRESSIVE_APERTURE && !closed && !failed && !gpuMeshes.isEmpty());
   }

   // ABI retained for the recovered PreviewClient aperture renderer.
   void draw(RenderLevelStageEvent event,double dx,double dy,double dz){
      if(TERRAIN_SAMPLE && reuseCompileBuffers && level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)){
         try{
            if(!net.irisshaders.iris.api.v0.IrisApi.getInstance().isShaderPackInUse())
               probePortalTerrain(event,dx,dy,dz);
         }catch(LinkageError ignored){}
      }
      if(!Boolean.getBoolean("nativecloud.wideTargetFogQa")){
         drawSubmittedLayers(event,dx,dy,dz);return;
      }
      try{
         if(net.irisshaders.iris.api.v0.IrisApi.getInstance().isShaderPackInUse()){
            drawSubmittedLayers(event,dx,dy,dz);return;
         }
      }catch(LinkageError ignored){}
      float originalStart=RenderSystem.getShaderFogStart(), originalEnd=RenderSystem.getShaderFogEnd();
      double eyeY=event.getCamera().getPosition().y-dy;
      var range=PortalPreviewFog.forTerrain(originalStart,originalEnd,eyeY,surfaceAnchorY);
      try{
         RenderSystem.setShaderFogStart(range.start());
         RenderSystem.setShaderFogEnd(range.end());
         int drawn=drawSubmittedLayers(event,dx,dy,dz);
         if(drawn>0&&!previewFogReported){
            previewFogReported=true;
            LOG.info("NATIVE_PORTAL_TARGET_FOG eyeY={} surfaceY={} sourceEnd={} portalEnd={} submitted={}",
               eyeY,surfaceAnchorY,originalEnd,range.end(),drawn);
         }
      }finally{
         RenderSystem.setShaderFogStart(originalStart);
         RenderSystem.setShaderFogEnd(originalEnd);
      }
   }

   /** Once per preview, query only real terrain layers with and without source depth;
    * retain the actual aperture stencil in both cases. Writes are disabled. */
   private void probePortalTerrain(RenderLevelStageEvent event,double dx,double dy,double dz){
      if(previewTerrainReported || !modelReady())return;
      final int samples=org.lwjgl.opengl.GL15.GL_SAMPLES_PASSED;
      final int available=org.lwjgl.opengl.GL15.GL_QUERY_RESULT_AVAILABLE;
      final int result=org.lwjgl.opengl.GL15.GL_QUERY_RESULT;
      if(previewDepthQuery!=0){
         if(org.lwjgl.opengl.GL15.glGetQueryObjecti(previewDepthQuery,available)==0 ||
            org.lwjgl.opengl.GL15.glGetQueryObjecti(previewStencilQuery,available)==0)return;
         int withDepth=org.lwjgl.opengl.GL15.glGetQueryObjectui(previewDepthQuery,result);
         int stencilOnly=org.lwjgl.opengl.GL15.glGetQueryObjectui(previewStencilQuery,result);
         LOG.info("NATIVE_PORTAL_TERRAIN_SAMPLES depth={} stencilOnly={} camera={} targetEyeY={} surfaceY={}",
            withDepth,stencilOnly,event.getCamera().getPosition(),event.getCamera().getPosition().y-dy,surfaceAnchorY);
         deleteTerrainQueries();
         previewTerrainReported=true;
         return;
      }
      if(org.lwjgl.opengl.GL15.glGetQueryi(samples,org.lwjgl.opengl.GL15.GL_CURRENT_QUERY)!=0)return;
      previewDepthQuery=org.lwjgl.opengl.GL15.glGenQueries();
      previewStencilQuery=org.lwjgl.opengl.GL15.glGenQueries();
      for(boolean useDepth:new boolean[]{true,false}){
         org.lwjgl.opengl.GL15.glBeginQuery(samples,useDepth?previewDepthQuery:previewStencilQuery);
         try{
            drawSubmittedLayers(event,dx,dy,dz,
               section->section.minBlockY()>=surfaceAnchorY-32&&section.minBlockY()<=surfaceAnchorY+48,
               useDepth?1:2,event.getProjectionMatrix());
         }finally{org.lwjgl.opengl.GL15.glEndQuery(samples);}
      }
   }

   private void deleteTerrainQueries(){
      if(previewDepthQuery!=0)org.lwjgl.opengl.GL15.glDeleteQueries(previewDepthQuery);
      if(previewStencilQuery!=0)org.lwjgl.opengl.GL15.glDeleteQueries(previewStencilQuery);
      previewDepthQuery=previewStencilQuery=0;
   }

   int drawSubmittedLayers(RenderLevelStageEvent event,double dx,double dy,double dz){
      return drawSubmittedLayers(event,dx,dy,dz,section->true);
   }

   int drawSubmittedLayers(RenderLevelStageEvent event,double dx,double dy,double dz,java.util.function.Predicate<SectionPos> needsCarry){
      return drawSubmittedLayers(event,dx,dy,dz,needsCarry,0,event.getProjectionMatrix());
   }

   PortalCloudAtmosphereQa.Sky sky() { return PortalCloudAtmosphereQa.get(cloudScene,level.dimension().location()); }
   int drawIrisPhase(RenderLevelStageEvent event,double dx,double dy,double dz,
         net.irisshaders.iris.pipeline.IrisRenderingPipeline pipeline,boolean translucent){
      return drawSubmittedLayers(event,dx,dy,dz,section->true,0,event.getProjectionMatrix(),pipeline,translucent);
   }
   private int drawSubmittedLayers(RenderLevelStageEvent event,double dx,double dy,double dz,
         java.util.function.Predicate<SectionPos> needsCarry,int probe,Matrix4f projection){
      return drawSubmittedLayers(event,dx,dy,dz,needsCarry,probe,projection,null,false);
   }
   private int drawSubmittedLayers(RenderLevelStageEvent event,double dx,double dy,double dz,
         java.util.function.Predicate<SectionPos> needsCarry,int probe,Matrix4f projection,
         net.irisshaders.iris.pipeline.IrisRenderingPipeline pipeline,boolean translucent){
      if(!previewReady())return 0;
      Vec3 camera=event.getCamera().getPosition();
      int submitted=0;
      for(Compiled mesh:gpuMeshes){
         if(!needsCarry.test(mesh.section()))continue;
         var layer=mesh.layer();
         if(pipeline!=null){
            boolean blend=layer==RenderType.translucent()||layer==RenderType.tripwire();
            if(blend!=translucent)continue;
            var phase=net.irisshaders.iris.pipeline.WorldRenderingPhase.fromTerrainRenderType(layer);
            if(phase!=null)pipeline.setPhase(phase);
         }
         layer.setupRenderState();
         try{
            var shader=RenderSystem.getShader();
            if(shader==null||mesh.geometry().isInvalid())continue;
            if(bindDeferredLight)deferredTexture.turnOnLightLayer();
            if(probe!=0){
               RenderSystem.colorMask(false,false,false,false);
               RenderSystem.depthMask(false);
               if(probe==2)RenderSystem.disableDepthTest();
            }
            var translated=new Matrix4f(event.getModelViewMatrix()).translate(
               (float)(mesh.section().minBlockX()+dx-camera.x),
               (float)(mesh.section().minBlockY()+dy-camera.y),
               (float)(mesh.section().minBlockZ()+dz-camera.z));
            mesh.geometry().bind();
            mesh.geometry().drawWithShader(translated,projection,shader);
            submitted++;
         }finally{
            if(probe!=0){
               RenderSystem.colorMask(true,true,true,true);
               RenderSystem.depthMask(true);
               if(probe==2)RenderSystem.enableDepthTest();
            }
            VertexBuffer.unbind();
            layer.clearRenderState();
         }
      }
      return submitted;
   }

   int drawRotatingTerrain(RenderLevelStageEvent event,double dx,double dy,double dz,Matrix4f projection){
      float start=RenderSystem.getShaderFogStart(),end=RenderSystem.getShaderFogEnd();
      var range=PortalPreviewFog.forTerrain(start,end,event.getCamera().getPosition().y-dy,surfaceAnchorY);
      try{
         RenderSystem.setShaderFogStart(range.start());
         RenderSystem.setShaderFogEnd(range.end());
         return drawSubmittedLayers(event,dx,dy,dz,section->true,0,projection);
      }finally{
         RenderSystem.setShaderFogStart(start);
         RenderSystem.setShaderFogEnd(end);
      }
   }

   void drawRemoteClouds(RenderLevelStageEvent event,double dx,double dy,double dz) {
      if(!PortalCloudAtmosphereQa.ENABLED||!modelReady()||cloudSuppressedForComparison()
         ||Minecraft.getInstance().options.getCloudsType()==net.minecraft.client.CloudStatus.OFF
         ||!level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD))return;
      // Iris has a separate composite pipeline. The native stencil experiment is deliberately tested without active shaders.
      try{
         if(net.irisshaders.iris.api.v0.IrisApi.getInstance().isShaderPackInUse())return;
      }catch(LinkageError ignored){}
      var state=PortalCloudAtmosphereQa.get(cloudScene,level.dimension().location());
      if(state==null||Float.isNaN(level.effects().getCloudHeight()))return;
      var access=(dev.realwalkers.mixin.PortalCloudRendererAccess)(Object)renderer;
      level.setDayTime(state.daylight()); level.setGameTime(state.tick());
      level.setRainLevel(state.rain()); level.setThunderLevel(state.thunder());
      access.realwalkers$portalCloudLevel(level);
      access.realwalkers$portalCloudTicks((int)state.tick());
      var camera=event.getCamera().getPosition();
      float partial=event.getPartialTick().getGameTimeDeltaPartialTick(false);
      try{
         if(Boolean.getBoolean("nativecloud.targetCloudSheetQa")) {
            if(cloudSheet==null)cloudSheet=new PortalCloudSheetQa();
            if(!cloudSheet.draw(event,camera.x-dx,camera.y-dy,camera.z-dz,
               level.effects().getCloudHeight(),state.tick(),level.getCloudColor(partial)))return;
         }else renderer.renderClouds(new com.mojang.blaze3d.vertex.PoseStack(),event.getModelViewMatrix(),
            event.getProjectionMatrix(),partial,camera.x-dx,camera.y-dy,camera.z-dz);
         if(!firstCloudDraw){
            firstCloudDraw=true;
            LOG.info("NATIVE_TARGET_CLOUD_DRAW destination={} worldCloudY={} transformedEyeY={} day={}",
               level.dimension().location(),level.effects().getCloudHeight(),camera.y-dy,state.daylight());
         }
      }finally{access.realwalkers$portalCloudLevel(null);}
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
      PortalLevelRendererQa.forget(this.level);
      deleteTerrainQueries();
      closeCompileBuffers();
      for (DetachedDestination.Compiled var2 : this.gpuMeshes) {
         var2.geometry().close();
      }

      this.gpuMeshes.clear();
      this.pending.clear();
      this.dirtyLive.clear();
      if(cloudSheet!=null)cloudSheet.close();
      this.renderer.close();
   }

   private static record Compiled(SectionPos section, RenderType layer, VertexBuffer geometry) {
   }

   private static final class InactiveRenderer extends LevelRenderer {
      InactiveRenderer(Minecraft var1) {
         super(var1, var1.getEntityRenderDispatcher(), var1.getBlockEntityRenderDispatcher(), var1.renderBuffers());
      }

      // Hydrating a spawner during snapshot receipt triggers blockChanged. This
      // renderer has no live Sodium section manager; the detached compiler builds
      // every section after all snapshot chunks finish hydrating.
      @Override public void blockChanged(net.minecraft.world.level.BlockGetter world,BlockPos pos,
         net.minecraft.world.level.block.state.BlockState oldState,
         net.minecraft.world.level.block.state.BlockState newState,int flags) {}
      @Override public void setBlockDirty(BlockPos pos,net.minecraft.world.level.block.state.BlockState oldState,
         net.minecraft.world.level.block.state.BlockState newState) {}
      public void onChunkLoaded(ChunkPos var1) {
      }

      public void setSectionDirty(int var1, int var2, int var3) {
      }

      public void setSectionDirtyWithNeighbors(int var1, int var2, int var3) {
      }
   }
}
