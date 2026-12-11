package dev.cloudwindow;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type;
import net.minecraft.resources.ResourceLocation;

record Preview(BlockPos pane, boolean open, boolean upward, double targetX, double targetY, double targetZ, List<Preview.Cell> cells)
   implements CustomPacketPayload {
   static final Type<Preview> TYPE = new Type(ResourceLocation.fromNamespaceAndPath("native_cloud_window", "preview"));
   static final StreamCodec<RegistryFriendlyByteBuf, Preview> CODEC = StreamCodec.of((var0, var1) -> {
      var0.writeBlockPos(var1.pane);
      var0.writeBoolean(var1.open);
      var0.writeBoolean(var1.upward);
      var0.writeDouble(var1.targetX);
      var0.writeDouble(var1.targetY);
      var0.writeDouble(var1.targetZ);
      var0.writeVarInt(var1.cells.size());

      for (Preview.Cell var3 : var1.cells) {
         var0.writeByte(var3.x);
         var0.writeByte(var3.y);
         var0.writeByte(var3.z);
         var0.writeInt(var3.color);
      }
   }, var0 -> {
      BlockPos var1 = var0.readBlockPos();
      boolean var2 = var0.readBoolean();
      boolean var3 = var0.readBoolean();
      double var4 = var0.readDouble();
      double var6 = var0.readDouble();
      double var8 = var0.readDouble();
      int var10 = var0.readVarInt();
      if (var10 >= 0 && var10 <= 768) {
         ArrayList var11 = new ArrayList(var10);

         for (int var12 = 0; var12 < var10; var12++) {
            var11.add(new Preview.Cell(var0.readByte(), var0.readByte(), var0.readByte(), var0.readInt()));
         }

         return new Preview(var1, var2, var3, var4, var6, var8, List.copyOf(var11));
      } else {
         throw new IllegalArgumentException("Portal mesh exceeds packet limit");
      }
   });

   public Type<Preview> type() {
      return TYPE;
   }

   static record Cell(int x, int y, int z, int color) {
   }
}
