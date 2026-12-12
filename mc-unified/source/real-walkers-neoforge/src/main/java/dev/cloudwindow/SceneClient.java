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
   private static final boolean RETAIN_WARMING_SURVEY = Boolean.getBoolean("nativecloud.retainWarmingPortalSurveyQa");
   private static final boolean PORTAL_MESH_BUDGET = Boolean.getBoolean("nativecloud.portalTerrainBudgetQa");
   private static final Logger LOG = LoggerFactory.getLogger("native_cloud_scene");
   private static SceneClient.Stage stage;
   private static final RemoteSceneStore<DetachedDestination> REMOTE=
      new RemoteSceneStore<>(2,12_000_000_000L,DetachedDestination::close);
   private static SceneClient.Arrival arrival;
   private static SceneClient.Carry carry;
   // One additional bounded client scene, never promoted as an authority for ship travel.
   private static SceneClient.Stage preservedSurvey;
   private static boolean reportedPreservedUse;

   // Legacy redirect cannot prove the server view radius. Leave vanilla active if an
   // overlay is installed without its matching respawn mixin.
   public static ClientLevel adoptPreparedLevel(ClientPacketListener connection,ResourceKey<Level> dimension,
         Holder<DimensionType> type,LevelRenderer renderer,int simulation,boolean debug,long seed){
      return null;
   }

   public static ClientLevel adoptPreparedLevel(
      ClientPacketListener var0, ResourceKey<Level> var1, Holder<DimensionType> var2, LevelRenderer var3, int liveRadius, int var4, boolean var5, long var6
   ) {
      SceneClient.Stage var8 = stage;
      Minecraft var9 = Minecraft.getInstance();
      if (ADOPT_DETACHED
         && !var5
         && var8 != null
         && var8.acknowledged
         && var8.detached != null
         && var8.readyForHandoff()
         && var9.getConnection() == var0
         && var8.connection == var0
         && var9.level == var8.source
         && var8.dimension.equals(var1.location())
         && var8.metadata.biomeSeed() == var6
         && var2.unwrapKey().map(var1x -> var1x.location().equals(var8.metadata.dimensionType())).orElse(false)
         && (System.nanoTime() - var8.created <= 20000000000L || liveRotationSurvey(var8))) {
         if(!var8.detached.acceptsLiveViewDistance(liveRadius)){
            LOG.info("NATIVE_SCENE adoption left to vanilla: prepared view radius {} != negotiated {}",
               var8.detached.preparedViewDistance(),liveRadius);
            return null;
         }
         if(var8.pairedFace())var8.ownsWideLevel=true;
         else reuseSurveyLevel(var8, liveRadius);
         ClientLevel var10 = var8.detached.level;
         if (var10 instanceof PreparedLevelRendererAccess var11) {
            var retained=PortalLevelRendererQa.preparedFor(var10);
            var11.realwalkers$attachLiveRenderer(retained==null?var3:retained);
            var10.setServerSimulationDistance(var4);
            var8.adopted = true;
            PortalFrameTelemetry.adopted(var8.dimension.toString());
            PortalSwitchTiming.arm(var8.dimension.toString());
            PortalIrisReuse.arm(var8.source.dimension().location().toString(),var8.dimension.toString());
            armPreparedArrival(var8);
            transferSurveyToCarry(var8);
            LOG.info("NATIVE_SCENE reused detached world during authoritative transition to {} radius={}", var8.dimension,liveRadius);
            return var10;
         } else {
            return null;
         }
      } else {
         return null;
      }
   }

   static ClientLevel prepareDirectPortalWorld(ClientPacketListener connection,
      net.minecraft.network.protocol.game.CommonPlayerSpawnInfo info,LevelRenderer current,int radius,int simulation){
      var survey=preservedSurvey;
      if(survey==null||survey.detached==null||PortalLevelRendererQa.preparedFor(survey.detached.level)==null)return null;
      // Reject before adopting if the verified core would fall back to the ordinary level.
      if(stage==null||!compatibleSurvey(survey,stage)||!sameCorePayload(survey,stage))return null;
      return adoptPreparedLevel(connection,info.dimension(),info.dimensionType(),current,radius,simulation,info.isDebug(),info.seed());
   }

   static ClientLevel preparePairedFaceWorld(UUID gate,ClientPacketListener connection,
      net.minecraft.network.protocol.game.CommonPlayerSpawnInfo info,LevelRenderer current,int radius,int simulation){
      var candidate=stage;
      if(candidate==null||!candidate.gate.equals(gate)||candidate.detached==null||
         PortalLevelRendererQa.preparedFor(candidate.detached.level)==null)return null;
      var level=adoptPreparedLevel(connection,info.dimension(),info.dimensionType(),current,radius,simulation,info.isDebug(),info.seed());
      if(level!=null&&level instanceof PreparedLevelRendererAccess access){
         PortalLevelRendererQa.preferDrawn(Minecraft.getInstance(),level);
         var renderer=PortalLevelRendererQa.preparedFor(level);
         if(renderer!=null)access.realwalkers$attachLiveRenderer(renderer);
      }
      return level;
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
         && var3.readyForHandoff()
         && !var2.lease.expired(System.nanoTime());
   }

   /** Valid while vanilla binds the authoritative level, before it accepts its first chunk bundle. */
   public static boolean isAdoptingPreparedLevel(ClientLevel target){
      var pending=stage;
      return target!=null&&pending!=null&&pending.adopted&&pending.detached!=null&&pending.detached.level==target;
   }

   public static boolean wantsRetainedNativeRenderer(ClientLevel target,LevelRenderer candidate){
      return carry!=null&&carry.ownsWideLevel&&carry.scene.level==target
         && PortalLevelRendererQa.preparedFor(target)==candidate;
   }

   public static void logDeferredPortalScreen(ClientLevel var0) {
      LOG.info("NATIVE_SCENE deferred only the synchronous source-world frame for {}", var0.dimension().location());
   }

   private static void armPreparedArrival(SceneClient.Stage var0) {
      if (var0.detached != null && (carry == null || carry.scene != var0.detached)) {
         releaseCarry();
         ClientboundLevelChunkWithLightPacket var1 = var0.pieces.values().iterator().next();
         // In the opt-in one-way sky-deck fixture, terrain is meshed near the surface,
         // while actual entry is at the sky border. Keep the original aperture bounds for normal travel.
         int eyeAnchor=var0.anchorY;
         if(Boolean.getBoolean("nativecloud.sableOccupiedPreparedSceneQa")&&var0.width==2
            &&var0.dimension.equals(net.minecraft.world.level.Level.OVERWORLD.location())
            &&var0.source.dimension().location().equals(ResourceLocation.fromNamespaceAndPath("angel_cloud_gate","heaven"))){
            eyeAnchor=319;
         }
         carry = new SceneClient.Carry(var0.detached, eyeAnchor, var1.getX(), var1.getZ(),var0.width,eyeAnchor!=var0.anchorY);
         carry.ownsWideLevel=var0.ownsWideLevel;
         arrival = new SceneClient.Arrival(var0.dimension, carry.armedAt, carry.paneCx, carry.paneCz,var0.width);
      }
   }

   /**
    * Prefer the exact ClientLevel used by the aperture, instead of a second copy of its core.
    * This changes world ownership only: the renderer and native hull still have separate gates.
    */
   private static void reuseSurveyLevel(Stage destination,int liveRadius) {
      if(!Boolean.getBoolean("nativecloud.portalReuseSurveyLevelQa"))return;
      var survey=preservedSurvey;
      if(!compatibleSurvey(survey,destination)
         ||!survey.detached.acceptsLiveViewDistance(liveRadius))return;
      // Adopt only if all authoritative core chunks match. Never show or apply an older
      // preview as live interaction state when a block or its lighting changed.
      if(!sameCorePayload(survey,destination)){
         LOG.info("NATIVE_SCENE live survey adoption skipped: newer core payload");
         return;
      }
      var old=destination.detached;
      destination.detached=survey.detached;
      destination.ownsWideLevel=true;
      survey.detached=null;
      discardSurvey();
      old.close();
      LOG.info("NATIVE_SCENE promoted exact {}x{} aperture ClientLevel and compiled meshes, validated {} fresh core chunks",
         survey.width,survey.width,destination.payloads.size());
   }

   private static boolean sameCorePayload(Stage survey,Stage destination){
      if(destination.payloads.size()!=destination.width*destination.width)return false;
      for(var entry:destination.payloads.entrySet()){
         if(!java.util.Arrays.equals(entry.getValue(),survey.payloads.get(entry.getKey())))return false;
      }
      return true;
   }

   private static boolean compatibleSurvey(Stage survey,Stage destination) {
      return survey!=null&&liveRotationSurvey(survey)&&survey.source==destination.source
         &&survey.connection==destination.connection&&survey.dimension.equals(destination.dimension)
         &&survey.metadata.biomeSeed()==destination.metadata.biomeSeed()
         &&survey.metadata.flat()==destination.metadata.flat()
         &&survey.metadata.dimensionType().equals(destination.metadata.dimensionType())
         &&RenderHandoffLease.sameSurveyCenter(survey.metadata.cx(),survey.metadata.cz(),survey.width,
            destination.metadata.cx(),destination.metadata.cz(),destination.width)
         &&survey.detached!=null&&survey.detached.modelReady();
   }

   private static void transferSurveyToCarry(Stage destination) {
      Stage survey=preservedSurvey;
      if(!Boolean.getBoolean("nativecloud.portalCarryWideSurveyQa")||carry==null
         ||carry.scene!=destination.detached||!compatibleSurvey(survey,destination))return;
      // Move mesh ownership only. The narrow verified destination remains the live ClientLevel.
      carry.farSurvey=survey.detached;
      survey.detached=null;
      discardSurvey();
      LOG.info("NATIVE_SCENE retained {}x{} far mesh through destination adoption",survey.width,survey.width);
   }

   static DetachedDestination splitDestination(UUID session){
      var mc=Minecraft.getInstance();
      var candidate=stage;
      return candidate!=null&&candidate.gate.equals(session)&&candidate.source==mc.level&&
         candidate.connection==mc.getConnection()&&(candidate.dimension.equals(Level.NETHER.location())||SplitAxisFlightQa.PHYSICAL&&candidate.dimension.equals(Level.OVERWORLD.location()))&&
         candidate.detached!=null&&candidate.detached.previewReady()?candidate.detached:null;
   }

   static DetachedDestination preparedFor(Preview preview) {
      if(!DRAW_DETACHED)return null;
      var mc=Minecraft.getInstance();
      var destination=preview.upward()?Gate.HEAVEN.location():Level.OVERWORLD.location();
      int x=net.minecraft.util.Mth.floor(preview.targetX())>>4;
      int z=net.minecraft.util.Mth.floor(preview.targetZ())>>4;
      var survey=preservedSurvey;
      if(survey!=null&&liveRotationSurvey(survey)&&matchesView(survey,mc,destination,x,z)){
         if(!reportedPreservedUse){
            LOG.info("NATIVE_SCENE wide terrain still used by aperture while occupied arrival prewarms; layers={}",survey.width*survey.width);
            reportedPreservedUse=true;
         }
         return survey.detached;
      }
      var current=stage;
      return current!=null&&current.source==mc.level&&current.connection==mc.getConnection()&&
         current.dimension.equals(destination)&&current.detached!=null&&current.detached.previewReady()
         &&(!Boolean.getBoolean("nativecloud.progressiveApertureQa")||current.containsChunk(x,z))?current.detached:null;
   }

   private static boolean matchesView(Stage s,Minecraft mc,ResourceLocation dimension,int cx,int cz){
      return s!=null&&s.connection==mc.getConnection()&&s.source==mc.level&&s.dimension.equals(dimension)
         &&s.detached!=null&&s.containsChunk(cx,cz)
         &&(RETAIN_WARMING_SURVEY?s.detached.previewReady():s.detached.modelReady());
   }

   private static void discardSurvey(){
      if(preservedSurvey!=null){
         preservedSurvey.dispose();
         preservedSurvey=null;
      }
      reportedPreservedUse=false;
   }

   static void receiveVisibleBlock(ScenePackets.VisibleBlock packet){
      if(!NativeCloud.LIVE_BLOCK_QA)return;
      var mc=Minecraft.getInstance();
      Stage candidate=preservedSurvey!=null&&preservedSurvey.gate.equals(packet.gate())?preservedSurvey:stage;
      if(candidate==null||candidate.detached==null||candidate.connection!=mc.getConnection()
         ||candidate.source!=mc.level||!candidate.gate.equals(packet.gate())||!candidate.dimension.equals(packet.dimension())
         ||candidate.adopted||!candidate.acknowledged
         ||!candidate.containsChunk(packet.pos().getX()>>4,packet.pos().getZ()>>4))return;
      int id=packet.state();
      if(id<0||id>=net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY.size())return;
      if(candidate.detached.liveBlock(packet.pos(),net.minecraft.world.level.block.Block.stateById(id))){
         // The serialized starting snapshot no longer proves equivalence for this column.
         candidate.payloads.remove(ChunkPos.asLong(packet.pos().getX()>>4,packet.pos().getZ()>>4));
         if(candidate.pairedFace()){
            var section=net.minecraft.core.SectionPos.of(packet.pos());
            var prepared=PortalLevelRendererQa.preparedFor(candidate.detached.level);
            if(prepared!=null)prepared.setSectionDirtyWithNeighbors(section.x(),section.y(),section.z());
            PortalDestinationIris.invalidateSection(candidate.detached.level,section);
         }
         LOG.info("PORTAL_LIVE_BLOCK applied destination={} pos={} state={} while active={}",packet.dimension(),
            packet.pos(),id,mc.level.dimension().location());
      }
   }

   static boolean receive(ScenePackets.Piece var0) {
      Minecraft mc=Minecraft.getInstance();
      ClientLevel source=mc.level;
      ClientPacketListener connection=mc.getConnection();
      if(source==null||connection==null||source.dimension().location().equals(var0.dimension()))return false;
      if (stage == null || stage.source!=source || stage.connection!=connection || !stage.gate.equals(var0.gate())) {
         var incoming=new SceneClient.Stage(var0,source,connection);
         if(stage!=null){
            boolean keep=Boolean.getBoolean("nativecloud.portalKeepWideSurveyQa")&&
               stage.width>=6&&incoming.width>=4&&incoming.width<stage.width&&
               stage.source==source&&stage.connection==connection&&stage.dimension.equals(incoming.dimension)&&
               stage.detached!=null&&liveRotationSurvey(stage)&&
               ((stage.acknowledged&&stage.detached.modelReady())||
                 (RETAIN_WARMING_SURVEY&&stage.metadata.biomeSeed()==incoming.metadata.biomeSeed()&&
                  stage.metadata.flat()==incoming.metadata.flat()&&
                  stage.metadata.dimensionType().equals(incoming.metadata.dimensionType())&&
                  RenderHandoffLease.sameSurveyCenter(stage.metadata.cx(),stage.metadata.cz(),stage.width,
                     incoming.metadata.cx(),incoming.metadata.cz(),incoming.width)));
            if(keep){
               discardSurvey();
               preservedSurvey=stage;
               LOG.info("NATIVE_SCENE retained {}x{} survey independently of {}x{} occupied arrival, terrainComplete={}",stage.width,stage.width,incoming.width,incoming.width,stage.detached.modelReady());
            }else stage.retire(System.nanoTime());
         }
         stage=incoming;
      }

      if (stage.dimension.equals(var0.dimension())
         && stage.metadata.dimensionType().equals(var0.dimensionType())
         && stage.metadata.biomeSeed() == var0.biomeSeed()
         && stage.metadata.anchorY() == var0.anchorY()
         && stage.metadata.flat() == var0.flat()
         && !stage.acknowledged) {
         ClientLevel var1 = Minecraft.getInstance().level;
         if (var1 == null) {
            return false;
         } else {
            long var2 = ChunkPos.asLong(var0.cx(), var0.cz());
            if (!stage.containsChunk(var0.cx(),var0.cz()) || stage.pieces.containsKey(Long.valueOf(var2))) {
               return false;
            } else {
               RegistryFriendlyByteBuf var4 = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(var0.payload()), var1.registryAccess());

               try {
                  ClientboundLevelChunkWithLightPacket var5 = (ClientboundLevelChunkWithLightPacket)ClientboundLevelChunkWithLightPacket.STREAM_CODEC
                     .decode(var4);
                  if (var5.getX() != var0.cx() || var5.getZ() != var0.cz() || var4.isReadable()) {
                     return false;
                  }

                  stage.pieces.put(Long.valueOf(var2), var5);
                  if(DetachedDestination.VERIFY)stage.payloads.put(var2,var0.payload());
               } catch (RuntimeException var12) {
                  LOG.warn("Failed to stage a destination chunk; not acknowledging this scene", var12);
                  return false;
               } finally {
                  var4.release();
               }

               if (stage.pieces.size() != stage.width*stage.width) {
                  return false;
               } else if (DetachedDestination.VERIFY) {
                  try {
                     stage.detached=REMOTE.takeMatching(stage.address,stage.connection,stage.stamp(),stage.payloads,System.nanoTime());
                     if(stage.detached==null){
                        stage.detached = new DetachedDestination(Minecraft.getInstance(), stage.metadata, stage.pieces.values(),stage.width,stage.anchorY);
                     }else{
                        LOG.info("NATIVE_SCENE retained detached window reused for {} at chunk {},{} y={} (fresh payload match)",
                           stage.dimension,stage.metadata.cx(),stage.metadata.cz(),stage.metadata.anchorY());
                     }
                     return false;
                  } catch (LinkageError | RuntimeException var11) {
                     LOG.error("Detached destination did not prepare", var11);
                     return false;
                  }
               } else {
                  stage.acknowledged = true;
                  LOG.info("NATIVE_SCENE client prepared {} chunks for {}", stage.pieces.size(), stage.dimension);
                  return true;
               }
            }
         }
      } else {
         return false;
      }
   }

   @SubscribeEvent
   public static void unload(LoggingOut var0) {
      if(Boolean.getBoolean("nativecloud.portalDestinationIrisQa")){
         PortalDestinationIris.discard();
         PortalDestinationIris.releaseParked();
      }
      DetachedDestination.releaseDeferredLight();
      SplitAxisFlightQa.clearClient();
      if (stage != null) {
         stage.dispose();
      }

      stage = null;
      discardSurvey();
      REMOTE.clear();
      PortalFrameTelemetry.reset();
      PortalSwitchTiming.clear();
      PortalIrisReuse.clear();
      arrival = null;
      releaseCarry();
   }

   private static boolean liveRotationSurvey(Stage stage){
      var split=SplitAxisFlightQa.client;
      if(SplitAxisFlightQa.ENABLED&&split!=null&&stage.gate.equals(split.session())&&(stage.dimension.equals(Level.NETHER.location())||SplitAxisFlightQa.PHYSICAL&&stage.dimension.equals(Level.OVERWORLD.location()))){
         var mc=Minecraft.getInstance();
         return mc.level==stage.source&&mc.getConnection()==stage.connection&&
            PortalCloudAtmosphereQa.get(stage.gate,stage.dimension)!=null;
      }
      // A fresh server snapshot renews only the matching authenticated stage.
      // Stop retaining on gate close/connection change and retain the old behavior elsewhere.
      boolean rotate=Boolean.getBoolean("nativecloud.rotatingSeamPreviewQa")&&stage.width>=6;
      boolean showcase=Boolean.getBoolean("nativecloud.portalShowcaseCameraQa")&&stage.width>=4;
      if((!rotate&&!showcase)||System.nanoTime()-stage.created>=(rotate?900_000_000_000L:90_000_000_000L))return false;
      var mc=Minecraft.getInstance();
      return mc.level==stage.source&&mc.getConnection()==stage.connection&&
         PortalCloudAtmosphereQa.get(stage.gate,stage.dimension)!=null;
   }

   @SubscribeEvent
   public static void prepareFrame(Pre var0) {
      PortalFrameTelemetry.pre();
      long now = System.nanoTime();
      REMOTE.expire(now);
      if(preservedSurvey==null && carry==null && stage==null)return;
      final long meshDeadline = now+4_000_000L;
      if(preservedSurvey!=null){
         if(!liveRotationSurvey(preservedSurvey))discardSurvey();
         else if(preservedSurvey.detached!=null){
            preservedSurvey.detached.prepareNextMeshes(1,meshDeadline);
            if(!RETAIN_WARMING_SURVEY||preservedSurvey.detached.modelReady())
               PortalLevelRendererQa.prepare(Minecraft.getInstance(),preservedSurvey.detached.level);
         }
      }
      if (carry != null) {
         if (carry.lease.expired(System.nanoTime())) {
            releaseCarry();
         } else {
            carry.lease.beginFrame();
         }
      }

      SceneClient.Stage var1 = stage;
      if (var1 != null) {
         if (System.nanoTime() - var1.created > 20000000000L && !liveRotationSurvey(var1)) {
            stage = null;
            var1.retire(System.nanoTime());
         } else {
            if (var1.detached != null) {
               var1.detached.prepareNextMeshes(PORTAL_MESH_BUDGET?4:1,meshDeadline);
               if(var1.pairedFace()?var1.detached.modelReady():
                  RETAIN_WARMING_SURVEY&&var1.width>=6&&var1.readyForHandoff()&&liveRotationSurvey(var1))
                  PortalLevelRendererQa.prepare(Minecraft.getInstance(),var1.detached.level);
               if (!var1.acknowledged && var1.readyForHandoff()) {
                  var1.acknowledged = true;
                  PacketDistributor.sendToServer(new ScenePackets.Ready(var1.gate), new CustomPacketPayload[0]);
                  LOG.info("NATIVE_SCENE acknowledged detached scene for {} nativeTerrainReady={}", var1.dimension,var1.usesNativeAxisHandoff());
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

   @SubscribeEvent
   public static void measureFrameEnd(net.neoforged.neoforge.client.event.RenderFrameEvent.Post event){
      PortalFrameTelemetry.post();
   }

   private static void releaseCarry() {
      if (carry != null) {
         if(carry.farSurvey!=null)carry.farSurvey.close();
         carry.scene.close();
         carry = null;
      }
   }

   @SubscribeEvent
   public static void drawPrebuiltArrival(RenderLevelStageEvent event){
      if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES)return;
      Carry prepared=carry;
      if(prepared==null)return;
      Minecraft mc=Minecraft.getInstance();
      if(mc.level!=prepared.scene.level||mc.player==null||mc.player.level()!=mc.level)return;
      PortalSwitchTiming.mark(PortalSwitchTiming.Phase.FIRST_TARGET_STAGE);
      if(PortalLevelRendererQa.drawsAdoptedTerrain(mc.level,mc.levelRenderer)&&!(mc.screen instanceof ReceivingLevelScreen)){
         if(!prepared.reportedFirstDraw){
            prepared.reportedFirstDraw=true;
            LOG.info("PORTAL_NATIVE_RENDERER skipped duplicate arrival terrain; the retained renderer has live sections");
         }
         return;
      }
      Vec3 eye=event.getCamera().getPosition();
      int cx=(int)Math.floor(eye.x)>>4,cz=(int)Math.floor(eye.z)>>4;
      boolean cameraInside=HeavenReturnWindow.contains(prepared.paneCx,cx,prepared.width)
         &&HeavenReturnWindow.contains(prepared.paneCz,cz,prepared.width)
         &&RenderHandoffLease.cameraWithinVerticalWindow(prepared.width,prepared.anchorY,mc.player.getEyeY(),eye.y);
      // The tethered third-person camera is not the cross-dimension arrival point.
      var feet=mc.player.blockPosition();
      boolean loadedPlayerColumn=HeavenReturnWindow.contains(prepared.paneCx,feet.getX()>>4,prepared.width)
         &&HeavenReturnWindow.contains(prepared.paneCz,feet.getZ()>>4,prepared.width)
         &&mc.level.getChunkSource().getChunk(feet.getX()>>4,feet.getZ()>>4,ChunkStatus.FULL,false)!=null;
      boolean rearCapture=Boolean.getBoolean("nativecloud.portalShowcaseCameraQa")&&RenderHandoffLease.thirdPersonMayRender(
         prepared.width,event.getCamera().isDetached()&&event.getCamera().getEntity()==mc.player,
         loadedPlayerColumn,eye.distanceToSqr(mc.player.getEyePosition()));
      if(!cameraInside&&!rearCapture){
         if(prepared.skyDeckQa&&!prepared.reportedOutside){
            prepared.reportedOutside=true;
            LOG.info("NATIVE_SCENE sky-deck camera out of aperture eye={} anchor={} pane={},{}",eye,prepared.anchorY,prepared.paneCx,prepared.paneCz);
         }
         return;
      }
      long now=System.nanoTime();
      if(prepared.lease.expired(now)){
         if(prepared.skyDeckQa)LOG.info("NATIVE_SCENE sky-deck render lease expired before draw={}",!prepared.reportedFirstDraw);
         releaseCarry(); return;
      }
      prepared.lease.arrivedFrame(now);
      if(rearCapture&&!prepared.reportedRearCapture){
         prepared.reportedRearCapture=true;
         LOG.info("NATIVE_SCENE third-person arrival from ready rider column eye={} player={} oldWindowAccepted={}",
            eye,feet,cameraInside);
      }
      // A compiled player AIR section alone cannot prove the destination terrain drew.
      // While vanilla is still asking to paint its loading screen, submit the actual
      // detached geometry and only release early on confirmed live rendering later.
      boolean loading=mc.screen instanceof ReceivingLevelScreen;
      boolean wide=prepared.width>2;
      if(!wide&&!loading&&(!prepared.skyDeckQa||prepared.reportedFirstDraw)&&mc.levelRenderer.countRenderedSections()>0
         && mc.levelRenderer.isSectionCompiled(mc.player.blockPosition())){
         releaseCarry();
         return;
      }
      try{
         int submitted;
         java.util.function.Predicate<net.minecraft.core.SectionPos> farColumn=
            ss->RenderHandoffLease.outsideCore(prepared.paneCx,prepared.paneCz,prepared.width,ss.x(),ss.z());
         if(wide&&prepared.reportedFirstDraw&&!loading){
            // Merge by destination section, not the player's (often empty) section.
            // Do not overlay the same section after the live renderer has compiled it.
            var checks=new java.util.HashMap<net.minecraft.core.SectionPos,Boolean>();
            var visible=new int[1];
            submitted=prepared.scene.drawSubmittedLayers(event,0,0,0,section->checks.computeIfAbsent(section,ss->{
               if(prepared.ownsWideLevel&&farColumn.test(ss))return false;
               var from=ss.origin();
               var to=from.offset(16,16,16);
               if(event.getFrustum()!=null&&!event.getFrustum().isVisible(new net.minecraft.world.phys.AABB(from.getX(),from.getY(),from.getZ(),to.getX(),to.getY(),to.getZ())))return false;
               visible[0]++;
               return !mc.levelRenderer.isSectionCompiled(from);
            }));
            if(submitted==0&&visible[0]>0)prepared.liveStableFrames++;
            else prepared.liveStableFrames=0;
            prepared.mergeFrames++;
         }else submitted=prepared.scene.drawSubmittedLayers(event,0,0,0,ss->!prepared.ownsWideLevel||!farColumn.test(ss));
         if(prepared.skyDeckQa&&!prepared.reportedEligible){
            prepared.reportedEligible=true;
            LOG.info("NATIVE_SCENE sky-deck first draw attempt eye={} layers={} screen={}",eye,submitted,mc.screen==null?"none":mc.screen.getClass().getSimpleName());
         }
         // The pre-crossing survey never replaces live geometry or the verified near core.
         var farScene=prepared.ownsWideLevel?prepared.scene:prepared.farSurvey;
         if(farScene!=null){
            int far=farScene.drawSubmittedLayers(event,0,0,0,section->{
               if(!farColumn.test(section))return false;
               var from=section.origin();
               if(mc.levelRenderer.isSectionCompiled(from))return false;
               return event.getFrustum()==null||event.getFrustum().isVisible(new net.minecraft.world.phys.AABB(from.getX(),from.getY(),from.getZ(),from.getX()+16,from.getY()+16,from.getZ()+16));
            });
            if(far>0&&!prepared.reportedFarSurvey){
               prepared.reportedFarSurvey=true;
               LOG.info("NATIVE_SCENE submitted {} retained far layers in the live destination",far);
            }
            if(far>0)prepared.liveStableFrames=0;
         }
         if(prepared.liveStableFrames>=3){
            LOG.info("NATIVE_SCENE wide carry settled after {} frames",prepared.mergeFrames);
            releaseCarry();return;
         }
         // Far-only data must not satisfy the readiness condition.
         prepared.lease.submittedDestinationLayers(submitted);
         if(submitted>0){
            PortalFrameTelemetry.submitted();
            PortalSwitchTiming.mark(PortalSwitchTiming.Phase.FIRST_PREBUILT_LAYERS);
         }
         if(submitted>0&&!prepared.reportedFirstDraw){
            prepared.reportedFirstDraw=true;
            LOG.info("NATIVE_SCENE submitted {} prebuilt destination layers on first eligible render for {}",submitted,
               mc.level.dimension().location());
         }
      }catch(RuntimeException|LinkageError incompatible){
         LOG.warn("NATIVE_SCENE destination render did not complete; retaining vanilla loading flow",incompatible);
         releaseCarry();
      }
   }

   @SubscribeEvent
   public static void finishReadyScreen(net.neoforged.neoforge.client.event.ScreenEvent.Render.Pre event){
      var handoff=arrival;
      var prepared=carry;
      if(handoff==null || prepared==null || !(event.getScreen() instanceof ReceivingLevelScreen))return;
      var mc=Minecraft.getInstance();
      var player=mc.player;
      long now=System.nanoTime();
      if(prepared.lease.expired(now)){arrival=null;return;}
      if(mc.level!=prepared.scene.level||player==null||player.level()!=mc.level
         ||!handoff.dimension().equals(mc.level.dimension().location())||!prepared.lease.hasDestinationFrame())return;
      var feet=player.blockPosition();
      int cx=feet.getX()>>4,cz=feet.getZ()>>4;
      if(!HeavenReturnWindow.contains(handoff.paneCx(),cx,handoff.width())
         ||!HeavenReturnWindow.contains(handoff.paneCz(),cz,handoff.width())
         ||mc.level.getChunkSource().getChunk(cx,cz,ChunkStatus.FULL,false)==null)return;
      arrival=null;
      event.setCanceled(true);
      mc.setScreen(null);
      LOG.info("NATIVE_SCENE destination frame submitted before loading UI: {} ms, prebuilt draw=true",
         (now-handoff.start())/1000000L);
   }

   private static record Arrival(ResourceLocation dimension, long start, int paneCx, int paneCz,int width) {
   }

   private static final class Carry {
      final DetachedDestination scene;
      final int anchorY;
      final int paneCx;
      final int paneCz;
      final int width;
      final long armedAt = System.nanoTime();
      final RenderHandoffLease lease;
      final boolean skyDeckQa;
      DetachedDestination farSurvey;
      boolean ownsWideLevel;
      boolean reportedFirstDraw,reportedOutside,reportedEligible,reportedRearCapture,reportedFarSurvey;
      int liveStableFrames,mergeFrames;

      Carry(DetachedDestination var1, int var2, int var3, int var4,int width,boolean skyDeckQa) {
         this.scene = var1;
         this.anchorY = var2;
         this.paneCx = var3;
         this.paneCz = var4;
         this.width=width;
         this.skyDeckQa=skyDeckQa;
         this.lease=new RenderHandoffLease(armedAt,width>2?2_000_000_000L:RenderHandoffLease.DRAW_CAP_NS);
      }
   }

   private static final class Stage {
      final UUID gate;
      final ResourceLocation dimension;
      final ScenePackets.Piece metadata;
      final ClientLevel source;
      final ClientPacketListener connection;
      final RemoteSceneStore.Address address;
      final int width,anchorY;
      final LinkedHashMap<Long,byte[]> payloads=new LinkedHashMap<>();
      final long created = System.nanoTime();
      final LinkedHashMap<Long, ClientboundLevelChunkWithLightPacket> pieces = new LinkedHashMap<>();
      DetachedDestination detached;
      boolean acknowledged;
      boolean adopted;
      boolean ownsWideLevel;

      Stage(ScenePackets.Piece var1,ClientLevel source,ClientPacketListener connection) {
         this.source=source;
         this.connection=connection;
         this.gate = var1.gate();
         this.dimension = var1.dimension();
         this.metadata = var1;
         boolean heavenReturn=source.dimension().location().toString().equals("angel_cloud_gate:heaven")
            && dimension.equals(Level.OVERWORLD.location());
         boolean split=SplitAxisFlightQa.ENABLED&&
            (source.dimension()==Level.OVERWORLD&&dimension.equals(Level.NETHER.location())||
             SplitAxisFlightQa.PHYSICAL&&source.dimension()==Level.NETHER&&dimension.equals(Level.OVERWORLD.location()));
         this.width=heavenReturn||split?HeavenReturnWindow.decodeWidth(var1.anchorY()):2;
         this.anchorY=HeavenReturnWindow.decodeHeight(var1.anchorY(),width);
         this.address=new RemoteSceneStore.Address(dimension.toString(),var1.cx(),var1.cz(),var1.anchorY());
      }

      boolean pairedFace(){
         var split=SplitAxisFlightQa.client;
         return split!=null&&split.faceMask()>=0&&split.session().equals(gate);
      }

      boolean usesNativeAxisHandoff(){
         var split=SplitAxisFlightQa.client;
         return split!=null&&(SplitAxisFlightQa.REQUIRE_CLIENT_READY||split.faceMask()>=0)&&split.session().equals(gate)
            && (dimension.equals(Level.OVERWORLD.location())||dimension.equals(Level.NETHER.location()));
      }

      boolean readyForHandoff(){
         if(detached==null)return false;
         if(!usesNativeAxisHandoff())return detached.modelReady();
         if(pairedFace()&&(!ADOPT_DETACHED||PortalLevelRendererQa.preparedFor(detached.level)==null))return false;
         if(pieces.size()!=width*width||!detached.previewReady()||
             !detached.acceptsLiveViewDistance(stamp().viewDistance())||
             !PortalDestinationIris.nativeTerrainProven(detached.level))return false;
         var player=Minecraft.getInstance().player;
         if(player==null)return false;
         int x=player.blockPosition().getX()>>4,z=player.blockPosition().getZ()>>4;
         for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)
            if(!detached.level.getChunkSource().hasChunk(x+dx,z+dz))return false;
         return true;
      }

      boolean containsChunk(int x,int z){
         return HeavenReturnWindow.contains(metadata.cx(),x,width)
             && HeavenReturnWindow.contains(metadata.cz(),z,width);
      }

      RemoteSceneStore.Stamp stamp(){
         int radius=connection instanceof PreparedPortalCapacity access?access.realwalkers$portalViewDistance():-1;
         return new RemoteSceneStore.Stamp(metadata.dimensionType().toString(),metadata.biomeSeed(),metadata.flat(),radius);
      }

      void retire(long now){
         if(detached!=null&&!adopted&&payloads.size()==width*width&&detached.modelReady()
            && (carry==null||carry.scene!=detached)){
            var currentStamp=stamp();
            if(detached.acceptsLiveViewDistance(currentStamp.viewDistance())){
               REMOTE.retain(address,connection,currentStamp,payloads,detached,now);
               detached=null;
            }
         }
         dispose();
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
