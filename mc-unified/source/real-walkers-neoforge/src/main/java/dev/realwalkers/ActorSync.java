package dev.realwalkers;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import org.slf4j.Logger;

public final class ActorSync {
   static final int MAX_ACTORS = 4096;
   private static final boolean TRACE = Boolean.getBoolean("realwalkers.actorTrace");
   private static final Logger LOG = LogUtils.getLogger();
   private static final Map<ServerPlayer, ActorSync.Snapshot> DELIVERIES = new WeakHashMap<>();
   private static volatile ActorSync.Snapshot view;

   public static void register(RegisterPayloadHandlersEvent var0) {
      var0.registrar("2").optional().playToClient(ActorSync.Snapshot.TYPE, ActorSync.Snapshot.CODEC, (var0x, var1) -> {
         view = var0x;
         if (TRACE) {
            LOG.info("[Actors] received {} render-only actors in {}", var0x.cast.size(), var0x.dimension);
         }
      });
   }

   public static void tick(Post var0) {
      if (var0.getEntity() instanceof ServerPlayer var1 && var1.connection != null) {
         ResourceLocation var6 = var1.serverLevel().dimension().location();
         ActorSync.Snapshot var3 = DELIVERIES.get(var1);
         if (var3 != null && var3.dimension.equals(var6) && var1.tickCount % 20 != 0) {
            return;
         }

         if (!NetworkRegistry.hasChannel(var1.connection, ActorSync.Snapshot.TYPE.id())) {
            return;
         }

         List var4 = ActorStage.get(var1.serverLevel()).actors();
         if (var3 != null && var3.dimension.equals(var6) && var3.cast.equals(var4)) {
            return;
         }

         if (var4.size() > 4096) {
            throw new IllegalStateException("ActorStage exceeded its protocol capacity");
         }

         ActorSync.Snapshot var5 = new ActorSync.Snapshot(var6, List.copyOf(var4));
         PacketDistributor.sendToPlayer(var1, var5, new CustomPacketPayload[0]);
         DELIVERIES.put(var1, var5);
         if (TRACE) {
            LOG.info("[Actors] sent {} render-only actors in {} (not server entities)", var4.size(), var6);
         }

         return;
      }
   }

   static ActorSync.Snapshot view() {
      return view;
   }

   static void clearClient() {
      view = null;
   }

   private ActorSync() {
   }

   static record Snapshot(ResourceLocation dimension, List<ActorStage.Cast> cast) implements CustomPacketPayload {
      static final Type<ActorSync.Snapshot> TYPE = new Type(ResourceLocation.fromNamespaceAndPath("realwalkers", "actor_snapshot"));
      static final StreamCodec<RegistryFriendlyByteBuf, ActorSync.Snapshot> CODEC = StreamCodec.of(ActorSync.Snapshot::write, ActorSync.Snapshot::read);

      public Type<ActorSync.Snapshot> type() {
         return TYPE;
      }

      private static void write(RegistryFriendlyByteBuf var0, ActorSync.Snapshot var1) {
         var0.writeResourceLocation(var1.dimension);
         var0.writeVarInt(var1.cast.size());

         for (ActorStage.Cast var3 : var1.cast) {
            var0.writeVarInt(var3.id());
            var0.writeInt(var3.x());
            var0.writeShort(var3.y());
            var0.writeInt(var3.z());
            var0.writeInt(var3.endX());
            var0.writeInt(var3.endZ());
            var0.writeShort(var3.phase());
            var0.writeByte(var3.palette());
         }
      }

      private static ActorSync.Snapshot read(RegistryFriendlyByteBuf var0) {
         ResourceLocation var1 = var0.readResourceLocation();
         int var2 = var0.readVarInt();
         if (var2 >= 0 && var2 <= 4096) {
            ArrayList var3 = new ArrayList(var2);

            for (int var4 = 0; var4 < var2; var4++) {
               int var5 = var0.readVarInt();
               int var6 = var0.readInt();
               short var7 = var0.readShort();
               int var8 = var0.readInt();
               int var9 = var0.readInt();
               int var10 = var0.readInt();
               int var11 = var0.readUnsignedShort();
               short var12 = var0.readUnsignedByte();
               if (var5 < 0 || outOfWorld(var6) || outOfWorld(var8) || outOfWorld(var9) || outOfWorld(var10) || var7 < -2048 || var7 > 2047 || var12 > 16) {
                  throw new IllegalArgumentException("Invalid actor record");
               }

               var3.add(new ActorStage.Cast(var5, var6, var7, var8, var9, var10, var11, var12));
            }

            return new ActorSync.Snapshot(var1, List.copyOf(var3));
         } else {
            throw new IllegalArgumentException("Invalid actor count " + var2);
         }
      }

      private static boolean outOfWorld(int var0) {
         return var0 < -30000000 || var0 > 30000000;
      }
   }
}
