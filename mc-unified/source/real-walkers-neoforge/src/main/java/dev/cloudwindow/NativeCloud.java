package dev.cloudwindow;

import angelgate.Gate;
import angelgate.PortalBridge;
import angelgate.PortalBridge.Aperture;
import dev.cloudwindow.Preview.Cell;
import dev.cloudwindow.ScenePackets.Piece;
import dev.cloudwindow.ScenePackets.Ready;
import dev.cloudwindow.WindowGeometry.Face;
import dev.cloudwindow.WindowGeometry.Opening;
import dev.cloudwindow.WindowGeometry.V;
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
   private static final HashMap<UUID, NativeCloud.Open> qaReverse = new HashMap<>();
   private static List<Open> apertures(){var result=new ArrayList<Open>(active.values());result.addAll(qaReverse.values());return result;}
   private static final boolean LIVE_INTEREST=Boolean.getBoolean("nativecloud.liveDestinationInterestQa");
   private static final TicketType<UUID> DESTINATION_INTEREST=TicketType.create("native_cloud_live_interest",UUID::compareTo);
   private static final TicketType<BlockPos> VIEW = TicketType.create("native_cloud_preview", Vec3i::compareTo, 240);
   private static final TicketType<BlockPos> APPROACH = TicketType.create("native_cloud_approach", Vec3i::compareTo, 65);
   private static final BlockPos MAIN_PANE = new BlockPos(0, Gate.ALTITUDE, 0);
   private static final BlockPos HEAVEN_PANE = new BlockPos(0, 127, 0);
   static final boolean LIVE_BLOCK_QA=Boolean.getBoolean("nativecloud.liveBlockDeltaQa");
   private static final boolean CROSS_TEST = Boolean.getBoolean("nativecloud.nativeTransportTest");

   public NativeCloud(IEventBus var1) {
      var1.addListener(NativeCloud::packets);
      NeoForge.EVENT_BUS.addListener(NativeCloud::tick);
      PortalBridge.register(NativeCloud::open);
   }

   private static void packets(RegisterPayloadHandlersEvent var0) {
      var0.registrar("5")
         .playToClient(Preview.TYPE, Preview.CODEC, (var0x, var1) -> var1.enqueueWork(() -> PreviewClient.receive(var0x)))
         .playToClient(Piece.TYPE, Piece.CODEC, (var0x, var1) -> var1.enqueueWork(() -> {
               if (SceneClient.receive(var0x)) {
                  var1.reply(new Ready(var0x.gate()));
               }
            }))
         .playToClient(ScenePackets.VisibleBlock.TYPE,ScenePackets.VisibleBlock.CODEC,(p,c)->c.enqueueWork(()->SceneClient.receiveVisibleBlock(p)))
         .playToServer(Ready.TYPE,Ready.CODEC,(ready,ctx)->ctx.enqueueWork(()->acceptSceneReady(ctx,ready)));
   }

   private static void acceptSceneReady(net.neoforged.neoforge.network.handling.IPayloadContext ctx,Ready ready) {
      if (!(ctx.player() instanceof ServerPlayer player)) return;
      SableOccupiedScenePrewarm.acknowledge(player,ready);
      for (Open aperture : apertures()) {
         Flight flight = aperture.flights.get(player.getUUID());
         if (flight != null && flight.sceneId.equals(ready.gate())
            && flight.nextPiece == coverage(aperture)*coverage(aperture) && player.serverLevel() == aperture.a.source()
            && previewDistanceSq(player.position(),aperture.a.origin()) < 256.0) {
            flight.sceneReady = true;
            break;
         }
      }
   }

   private static Runnable open(Aperture var0) {
      if (active.containsKey(var0.owner())) {
         throw new IllegalStateException("Only one open gate per angel");
      } else {
         ServerLevel var1 = var0.source().getServer().getLevel(var0.dimension());
         if (var1 == null) {
            throw new IllegalArgumentException("Heaven missing");
         } else {
            NativeCloud.Open var2 = new NativeCloud.Open(var0, var1);
            if(!liveInterest(var2))var1.getChunkSource().addRegionTicket(VIEW, new ChunkPos(var2.center), 2, var2.center);
            active.put(var0.owner(), var2);
            if(Boolean.getBoolean("nativecloud.sableOccupiedRoundTripQa")){
               var reversePane=var2.up()?HEAVEN_PANE:MAIN_PANE;
               var reverseOrigin=new Vec3(reversePane.getX()+.5,reversePane.getY()+.125,reversePane.getZ()+.5);
               var reverseTarget=new Vec3(var0.origin().x,var2.up()?Gate.ALTITUDE-.24:129.62,var0.origin().z);
               var back=new Open(new Aperture(var1,reversePane,var0.owner(),reverseOrigin,
                   new Vec3(1,0,0),new Vec3(0,0,var2.up()?-1:1),var0.source().dimension(),reverseTarget),var0.source());
               qaReverse.put(var0.owner(),back);
               if(!liveInterest(back))back.dst.getChunkSource().addRegionTicket(VIEW,new ChunkPos(back.center),2,back.center);
               LOG.info("HEAVEN_CAPTURE_REVERSE_APERTURE source={} target={}",var1.dimension().location(),back.dst.dimension().location());
            }
            return () -> {
               active.remove(var0.owner(), var2);
               var back=qaReverse.remove(var0.owner());
               if(back!=null){
                  if(liveInterest(back))releaseInterest(back);
                  else back.dst.getChunkSource().removeRegionTicket(VIEW,new ChunkPos(back.center),2,back.center);
                  for(UUID watcher:back.flights.keySet()){
                      var target=var0.source().getServer().getPlayerList().getPlayer(watcher);
                      if(target!=null)closePreview(back,target);
                  }
                  back.flights.clear();
               }
               if(liveInterest(var2))releaseInterest(var2);
               else var1.getChunkSource().removeRegionTicket(VIEW, new ChunkPos(var2.center), 2, var2.center);
               for (UUID watcher : var2.flights.keySet()) {
                  ServerPlayer target = var0.source().getServer().getPlayerList().getPlayer(watcher);
                  if (target != null) closePreview(var2, target);
               }
               var2.flights.clear();
            };
         }
      }
   }

   // Captured from the same ServerLevel callback used to notify ordinary chunk watchers.
   public static void destinationBlockChanged(ServerLevel level,BlockPos pos,net.minecraft.world.level.block.state.BlockState state){
      if(!LIVE_BLOCK_QA||active.isEmpty()||!level.getServer().isSameThread())return;
      for(var aperture:apertures()){
         if(aperture.dst!=level||!level.hasChunkAt(pos))continue;
         int width=coverage(aperture),x=pos.getX()>>4,z=pos.getZ()>>4,sy=pos.getY()>>4;
         if(!HeavenReturnWindow.contains(firstChunk(aperture.center.getX(),width),x,width)||
            !HeavenReturnWindow.contains(firstChunk(aperture.center.getZ(),width),z,width)||
            Math.abs(sy-(captureHeight(aperture)>>4))>1)continue;
         for(var entry:aperture.flights.entrySet()){
            var flight=entry.getValue();
            if(!flight.sceneReady)continue;
            // A bounded set coalesces multiple updates to the same position per server tick.
            if(flight.liveBlocks.size()<64||flight.liveBlocks.containsKey(pos))
               flight.liveBlocks.put(pos.immutable(),net.minecraft.world.level.block.Block.getId(state));
            else flight.liveOverflow=true;
         }
      }
   }

   private static void closePreview(Open aperture, ServerPlayer player) {
      Vec3 dst=aperture.a.destination();
      PacketDistributor.sendToPlayer(player,new Preview(aperture.a.pane(),false,aperture.up(),dst.x,dst.y,dst.z,List.of()));
   }

   private static void tick(Post event) {
      var server=event.getServer();
      if (server.getTickCount()%10==0) warmApproachingPlayers(event);
      // The open registry is populated only after the existing pane-break authorization.
      // One nearest aperture per player, because this client supports one preview at a time.
      var apertures=apertures();
      var chosen=new HashMap<UUID,Open>();
      for (ServerPlayer player: server.getPlayerList().getPlayers()) {
         if (player.isSpectator() || !player.isAlive()) continue;
         Open nearest=null;
         double distance=256.0;
         for (Open aperture: apertures) {
            if (player.serverLevel()!=aperture.a.source()) continue;
            double candidate=previewDistanceSq(player.position(),aperture.a.origin());
            if (candidate<distance) { nearest=aperture; distance=candidate; }
         }
         if(nearest!=null) chosen.put(player.getUUID(),nearest);
      }
      // Clear obsolete previews before sending any new preview this tick.
      for(Open aperture:apertures) {
         var it=aperture.flights.entrySet().iterator();
         while(it.hasNext()) {
            var f=it.next();
            if(chosen.get(f.getKey())==aperture)continue;
            ServerPlayer player=server.getPlayerList().getPlayer(f.getKey());
            if(player!=null&&player.serverLevel()==aperture.a.source())closePreview(aperture,player);
            it.remove();
         }
      }
      for(Open aperture: apertures) {
         Opening surface=new Opening(vec(aperture.a.origin()),aperture.up()?Face.DOWN:Face.UP,1.0,1.0);
         boolean watched=chosen.containsValue(aperture);
         if(liveInterest(aperture))tickInterest(aperture,watched,server.getTickCount());
         boolean ready=(!liveInterest(aperture)||watched)&&chunksReady(aperture);
         if(ready&&watched&&liveInterest(aperture)&&!aperture.reportedInterestReady){
            aperture.reportedInterestReady=true;
            LOG.info("PORTAL_LIVE_INTEREST {} real destination chunks ready; targetForcedChunks={}",coverage(aperture)*coverage(aperture),aperture.dst.getForcedChunks().size());
         }
         if(CROSS_TEST&&ready)passLooseEntities(aperture,surface);
         List<Preview.Cell> view=null;
         for(ServerPlayer player:List.copyOf(aperture.a.source().players())){
            if(chosen.get(player.getUUID())!=aperture||player.serverLevel()!=aperture.a.source())continue;
            Flight flight=aperture.flights.computeIfAbsent(player.getUUID(),u->new Flight());
            if(flight.liveOverflow){
               LOG.warn("PORTAL_LIVE_BLOCK subscription throttled: scene {} must revalidate before crossing",flight.sceneId);
               flight.liveBlocks.clear();flight.sceneReady=false;flight.liveOverflow=false;
            }else if(!flight.liveBlocks.isEmpty()){
               for(var change:flight.liveBlocks.entrySet())PacketDistributor.sendToPlayer(player,
                  new ScenePackets.VisibleBlock(flight.sceneId,aperture.dst.dimension().location(),change.getKey(),change.getValue()));
               flight.liveBlocks.clear();
            }
            Vec3 eye=player.getEyePosition();
            long tick=player.serverLevel().getGameTime();
            boolean occupiedScene=Boolean.getBoolean("nativecloud.sableOccupiedRoundTripQa")&&SableOccupiedScenePrewarm.ownsScene(player,aperture.dst);
            if(ready&&!occupiedScene&&!flight.sceneFailed&&flight.nextPiece<coverage(aperture)*coverage(aperture))sendNextPiece(aperture,flight,player);
            if(ready&&tick>=flight.next){
               flight.next=tick+20;
               if(view==null)view=snapshot(aperture);
               Vec3 dst=aperture.a.destination();
               PacketDistributor.sendToPlayer(player,new Preview(aperture.a.pane(),true,aperture.up(),dst.x,dst.y,dst.z,view));
               if(PortalCloudAtmosphereQa.ENABLED&&!occupiedScene)PortalCloudAtmosphereQa.send(aperture.dst,player,flight.sceneId);
               if(!flight.sent)LOG.info("NATIVE_CLOUD public preview sent pane={} destination={} opener={} observedWidthQA={}",aperture.a.pane(),aperture.dst.dimension().location(),player.getUUID().equals(aperture.a.owner()),ApertureWidthQa.SIDE);
               flight.sent=true;
            }
            if(CROSS_TEST&&ready&&flight.sent&&flight.sceneReady&&flight.previous!=null
               &&surface.crossed(vec(flight.previous),vec(eye))
               &&SableAttachmentGuard.allowCrossing(player,"aperture-player")){
               Vec3 dst=aperture.a.destination(), movement=player.getDeltaMovement();
               player.teleportTo(aperture.dst,dst.x+eye.x-aperture.a.origin().x,dst.y-player.getEyeHeight(),
                  dst.z+eye.z-aperture.a.origin().z,player.getYRot(),player.getXRot());
               if(player.serverLevel()==aperture.dst){
                  if(player.getAbilities().mayfly){player.getAbilities().flying=true;player.onUpdateAbilities();}
                  player.setDeltaMovement(movement);
                  player.connection.send(new ClientboundSetEntityMotionPacket(player));
                  LOG.info("NATIVE_CLOUD native transport reached {} opener={}",player.serverLevel().dimension().location(),player.getUUID().equals(aperture.a.owner()));
                  aperture.flights.remove(player.getUUID());
               }
            }
            flight.previous=eye;
         }
      }
   }

   private static int captureHeight(Open aperture){
      if(ApertureWidthQa.SIDE<=1||aperture.up())return aperture.center.getY();
      if(aperture.captureY!=null)return aperture.captureY;
      var world=aperture.dst;
      var heights=new java.util.ArrayList<Integer>(8);
      int top=aperture.center.getY();
      for(int x:new int[]{-10,0,10})for(int z:new int[]{-10,0,10}){
         if(x==0&&z==0)continue;
         BlockPos p=aperture.center.offset(x,0,z);
         if(!world.hasChunkAt(p))continue;
         int h=world.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,p.getX(),p.getZ());
         if(h<top-16 && h>world.getMinBuildHeight())heights.add(h);
      }
      heights.sort(Integer::compare);
      aperture.captureY=heights.isEmpty()?top:heights.get(heights.size()/2);
      LOG.info("WIDE_OVERVIEW sourcePaneY={} targetCrossingY={} captureAnchorY={} terrainSamples={}",
          aperture.a.pane().getY(),top,aperture.captureY,heights);
      return aperture.captureY;
   }
   private static void sendNextPiece(NativeCloud.Open var0, Flight flight, ServerPlayer var1) {
      int width=coverage(var0);
      int var2 = firstChunk(var0.center.getX(),width) + flight.nextPiece%width;
      int var3 = firstChunk(var0.center.getZ(),width) + flight.nextPiece/width;
      ServerChunkCache var4 = var0.dst.getChunkSource();
      LevelChunk var5 = var4.getChunkNow(var2, var3);
      if (var5 != null) {
         RegistryFriendlyByteBuf var6 = new RegistryFriendlyByteBuf(Unpooled.buffer(), var0.dst.registryAccess());

         try {
            ClientboundLevelChunkWithLightPacket var7 = new ClientboundLevelChunkWithLightPacket(var5, var4.getLightEngine(), null, null);
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC.encode(var6, var7);
            if (var6.readableBytes() > 900000) {
               flight.sceneFailed = true;
               LOG.warn("Destination chunk {},{} is too large for portal preload; keeping portal transfer closed", var2, var3);
               return;
            }

            Optional var8 = var0.dst.dimensionTypeRegistration().unwrapKey();
            if (!var8.isEmpty()) {
               Piece var9 = new Piece(
                  flight.sceneId,
                  var0.dst.dimension().location(),
                  ((ResourceKey)var8.get()).location(),
                  BiomeManager.obfuscateSeed(var0.dst.getSeed()),
                  var0.dst.getChunkSource().getGenerator() instanceof FlatLevelSource,
                  HeavenReturnWindow.encodeHeight(captureHeight(var0),width),
                  var2,
                  var3,
                  ByteBufUtil.getBytes(var6)
               );
               flight.nextPiece++;
               PacketDistributor.sendToPlayer(var1, var9, new CustomPacketPayload[0]);
               return;
            }

            flight.sceneFailed = true;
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

   private static void passLooseEntities(NativeCloud.Open var0, Opening var1) {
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

   private static double previewDistanceSq(Vec3 eye,Vec3 origin){
      return ApertureWidthQa.viewDistanceSquared(eye.x-origin.x,eye.y-origin.y,eye.z-origin.z);
   }
   private static int coverage(Open aperture){
      return Boolean.getBoolean("nativecloud.panoramaFullFootprintQa") && ApertureWidthQa.SIDE>1 && !aperture.up()
         ?HeavenReturnWindow.VIEWPORT:2;
   }
   private static int firstChunk(int coord,int width){return width==2?(coord-8)>>4:(coord>>4)-width/2;}
   private static boolean liveInterest(Open aperture){return LIVE_INTEREST&&coverage(aperture)>=4;}
   private static void tickInterest(Open aperture,boolean watched,int tick){
      if(!watched){
         if(aperture.installedInterest>0&&tick-aperture.lastWatchTick>=80)releaseInterest(aperture);
         return;
      }
      aperture.lastWatchTick=tick;
      if(aperture.interest==null){
         aperture.interest=PortalInterestWindow.centered(aperture.center.getX()>>4,aperture.center.getZ()>>4,coverage(aperture));
         LOG.info("PORTAL_LIVE_INTEREST begin destination={} chunks={}",aperture.dst.dimension().location(),aperture.interest.size());
      }
      var chunks=aperture.dst.getChunkSource();
      for(int budget=8;budget>0&&aperture.installedInterest<aperture.interest.size();budget--){
         var c=aperture.interest.get(aperture.installedInterest++);
         chunks.addRegionTicket(DESTINATION_INTEREST,new ChunkPos(c.x(),c.z()),c.ticketRadius(),aperture.a.owner());
      }
   }
   private static void releaseInterest(Open aperture){
      if(aperture.interest==null)return;
      var chunks=aperture.dst.getChunkSource();
      int removed=aperture.installedInterest;
      while(aperture.installedInterest>0){
         var c=aperture.interest.get(--aperture.installedInterest);
         chunks.removeRegionTicket(DESTINATION_INTEREST,new ChunkPos(c.x(),c.z()),c.ticketRadius(),aperture.a.owner());
      }
      aperture.interest=null;
      aperture.reportedInterestReady=false;
      LOG.info("PORTAL_LIVE_INTEREST released {} destination tickets",removed);
   }
   private static boolean chunksReady(Open aperture){
      int width=coverage(aperture),x=firstChunk(aperture.center.getX(),width),z=firstChunk(aperture.center.getZ(),width);
      for(int dx=0;dx<width;dx++)for(int dz=0;dz<width;dz++)
         if(aperture.dst.getChunkSource().getChunkNow(x+dx,z+dz)==null)return false;
      return true;
   }

   private static List<Cell> snapshot(NativeCloud.Open var0) {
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

                  var1.add(new Cell(var4, var5, var3, var8));
                  if (var1.size() >= 768) {
                     return List.copyOf(var1);
                  }
               }
            }
         }
      }

      return List.copyOf(var1);
   }

   static V vec(Vec3 var0) {
      return new V(var0.x, var0.y, var0.z);
   }

   private static final class Flight {
      final java.util.LinkedHashMap<BlockPos,Integer> liveBlocks=new java.util.LinkedHashMap<>();
      boolean liveOverflow;
      final UUID sceneId=UUID.randomUUID();
      Vec3 previous;
      long next;
      int nextPiece;
      boolean sent,sceneReady,sceneFailed;
   }
   private static final class Open {
      final Aperture a;
      final ServerLevel dst;
      final BlockPos center;
      Integer captureY;
      java.util.List<PortalInterestWindow.Column> interest;
      int lastWatchTick,installedInterest;
      boolean reportedInterestReady;
      final HashMap<UUID,Flight> flights=new HashMap<>();

      boolean up() {
         return this.a.source().dimension().equals(Level.OVERWORLD);
      }

      Open(Aperture var1, ServerLevel var2) {
         this.a = var1;
         this.dst = var2;
         this.center = BlockPos.containing(var1.destination());
      }
   }
}
