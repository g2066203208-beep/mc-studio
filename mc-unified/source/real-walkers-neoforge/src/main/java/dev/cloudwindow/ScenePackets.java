package dev.cloudwindow;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;

final class ScenePackets {
   static final int EXPECTED = 4;
   static final int MAX_BYTES = 900000;

   static record Piece(
      UUID gate, ResourceLocation dimension, ResourceLocation dimensionType, long biomeSeed, boolean flat, int anchorY, int cx, int cz, byte[] payload
   ) implements CustomPacketPayload {
      static final Type<ScenePackets.Piece> TYPE = new Type(ResourceLocation.fromNamespaceAndPath("native_cloud_window", "scene_chunk"));
      static final StreamCodec<RegistryFriendlyByteBuf, ScenePackets.Piece> CODEC = StreamCodec.of(
         (var0, var1) -> {
            var0.writeUUID(var1.gate);
            var0.writeResourceLocation(var1.dimension);
            var0.writeResourceLocation(var1.dimensionType);
            var0.writeLong(var1.biomeSeed);
            var0.writeBoolean(var1.flat);
            var0.writeInt(var1.anchorY);
            var0.writeInt(var1.cx);
            var0.writeInt(var1.cz);
            var0.writeByteArray(var1.payload);
         },
         var0 -> new ScenePackets.Piece(
               var0.readUUID(),
               var0.readResourceLocation(),
               var0.readResourceLocation(),
               var0.readLong(),
               var0.readBoolean(),
               var0.readInt(),
               var0.readInt(),
               var0.readInt(),
               var0.readByteArray(900000)
            )
      );

      public Type<ScenePackets.Piece> type() {
         return TYPE;
      }
   }

   record VisibleBlock(UUID gate,ResourceLocation dimension,net.minecraft.core.BlockPos pos,int state) implements CustomPacketPayload {
      static final Type<VisibleBlock> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath("native_cloud_window","visible_block"));
      static final StreamCodec<RegistryFriendlyByteBuf,VisibleBlock> CODEC=StreamCodec.of(
         (b,v)->{b.writeUUID(v.gate);b.writeResourceLocation(v.dimension);b.writeBlockPos(v.pos);b.writeVarInt(v.state);},
         b->new VisibleBlock(b.readUUID(),b.readResourceLocation(),b.readBlockPos(),b.readVarInt()));
      @Override public Type<VisibleBlock> type(){return TYPE;}
   }

   static record Ready(UUID gate) implements CustomPacketPayload {
      static final Type<ScenePackets.Ready> TYPE = new Type(ResourceLocation.fromNamespaceAndPath("native_cloud_window", "scene_ready"));
      static final StreamCodec<RegistryFriendlyByteBuf, ScenePackets.Ready> CODEC = StreamCodec.of(
         (var0, var1) -> var0.writeUUID(var1.gate), var0 -> new ScenePackets.Ready(var0.readUUID())
      );

      public Type<ScenePackets.Ready> type() {
         return TYPE;
      }
   }
}
