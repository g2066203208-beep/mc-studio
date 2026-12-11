from pathlib import Path
import sys
root=Path(sys.argv[1]); p=root/'NativeCloud.java'; s=p.read_text()
a=s.index('               NativeCloud.Open var2 = active.get(')
b=s.index('\n            }));',a)
s=s[:a]+'''               if (!(var1.player() instanceof ServerPlayer player)) return;
               for (Open aperture : active.values()) {
                  Flight flight = aperture.flights.get(player.getUUID());
                  if (flight != null && flight.sceneId.equals(var0x.gate())
                     && flight.nextPiece == 4 && player.serverLevel() == aperture.a.source()
                     && player.distanceToSqr(aperture.a.origin()) < 256.0) {
                     flight.sceneReady = true;
                     break;
                  }
               }'''+s[b:]
a=s.index('               ServerPlayer var3 = var0.source()'); b=s.index('\n            };',a)
s=s[:a]+'''               for (UUID watcher : var2.flights.keySet()) {
                  ServerPlayer target = var0.source().getServer().getPlayerList().getPlayer(watcher);
                  if (target != null) closePreview(var2, target);
               }
               var2.flights.clear();'''+s[b:]
a=s.index('   private static void tick('); b=s.index('   private static void sendNextPiece',a)
s=s[:a]+'''   private static void closePreview(Open aperture, ServerPlayer player) {
      Vec3 dst=aperture.a.destination();
      PacketDistributor.sendToPlayer(player,new Preview(aperture.a.pane(),false,aperture.up(),dst.x,dst.y,dst.z,List.of()));
   }

   private static void tick(Post event) {
      var server=event.getServer();
      if (server.getTickCount()%10==0) warmApproachingPlayers(event);
      // The open registry is populated only after the existing pane-break authorization.
      // One nearest aperture per player, because this client supports one preview at a time.
      var apertures=List.copyOf(active.values());
      var chosen=new HashMap<UUID,Open>();
      for (ServerPlayer player: server.getPlayerList().getPlayers()) {
         if (player.isSpectator() || !player.isAlive()) continue;
         Open nearest=null;
         double distance=256.0;
         for (Open aperture: apertures) {
            if (player.serverLevel()!=aperture.a.source()) continue;
            double candidate=player.distanceToSqr(aperture.a.origin());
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
         boolean ready=chunksReady(aperture);
         if(CROSS_TEST&&ready)passLooseEntities(aperture,surface);
         List<Preview.Cell> view=null;
         for(ServerPlayer player:List.copyOf(aperture.a.source().players())){
            if(chosen.get(player.getUUID())!=aperture||player.serverLevel()!=aperture.a.source())continue;
            Flight flight=aperture.flights.computeIfAbsent(player.getUUID(),u->new Flight());
            Vec3 eye=player.getEyePosition();
            long tick=player.serverLevel().getGameTime();
            if(ready&&!flight.sceneFailed&&flight.nextPiece<4)sendNextPiece(aperture,flight,player);
            if(ready&&tick>=flight.next){
               flight.next=tick+20;
               if(view==null)view=snapshot(aperture);
               Vec3 dst=aperture.a.destination();
               PacketDistributor.sendToPlayer(player,new Preview(aperture.a.pane(),true,aperture.up(),dst.x,dst.y,dst.z,view));
               if(!flight.sent)LOG.info("NATIVE_CLOUD public preview sent pane={} destination={} opener={}",aperture.a.pane(),aperture.dst.dimension().location(),player.getUUID().equals(aperture.a.owner()));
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

'''+s[b:]
s=s.replace('sendNextPiece(NativeCloud.Open var0, ServerPlayer var1)','sendNextPiece(NativeCloud.Open var0, Flight flight, ServerPlayer var1)')
a=s.index('   private static void sendNextPiece'); b=s.index('   private static void warmApproachingPlayers',a)
s=s[:a]+s[a:b].replace('var0.nextPiece','flight.nextPiece').replace('var0.sceneFailed','flight.sceneFailed').replace('var0.sceneId','flight.sceneId')+s[b:]
a=s.index('      final UUID sceneId ='); b=s.index('      boolean up()',a)
s=s[:a]+'''      final HashMap<UUID,Flight> flights=new HashMap<>();

'''+s[b:]
s=s.replace('   private static final class Open {','''   private static final class Flight {
      final UUID sceneId=UUID.randomUUID();
      Vec3 previous;
      long next;
      int nextPiece;
      boolean sent,sceneReady,sceneFailed;
   }
   private static final class Open {''')
p.write_text(s)
p=root/'PreviewClient.java';s=p.read_text();old='''         && var1.player != null
         && var1.player.getTeam() != null
         && var1.player.getTeam().getName().equals("angel")) {'''
assert s.count(old)==1
s=s.replace('List var21 = WindowGeometry.clipToWindow','List<V> var21 = WindowGeometry.clipToWindow').replace('List var22 = var21.stream()','List<V> var22 = var21.stream()').replace('ArrayList var14 = new ArrayList','ArrayList<PreviewClient.ScreenFace> var14 = new ArrayList')
p.write_text(s.replace(old,'''         && var1.player != null) {
         // Open previews are issued by the server only after an authorized break.'''))
