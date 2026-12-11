package dev.realwalkers.mixin;

import dev.cloudwindow.PreparedPortalCapacity;
import dev.cloudwindow.SceneClient;
import java.util.function.Supplier;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientLevel.ClientLevelData;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin({ClientPacketListener.class})
abstract class PreparedPortalRespawnMixin implements PreparedPortalCapacity {
   @Shadow
   private int serverChunkRadius;

   @Override
   public int realwalkers$portalViewDistance() {
      return this.serverChunkRadius;
   }

   @Redirect(
      method = {"handleRespawn"},
      at = @At(
         value = "NEW",
         target = "net/minecraft/client/multiplayer/ClientLevel"
      ),
      require = 0
   )
   private ClientLevel realwalkers$makeRespawnLevel(
      ClientPacketListener var1,
      ClientLevelData var2,
      ResourceKey<Level> var3,
      Holder<DimensionType> var4,
      int var5,
      int var6,
      Supplier<ProfilerFiller> var7,
      LevelRenderer var8,
      boolean var9,
      long var10
   ) {
      ClientLevel var12 = SceneClient.adoptPreparedLevel(var1, var3, var4, var8, var5, var6, var9, var10);
      return var12 != null ? var12 : new ClientLevel(var1, var2, var3, var4, var5, var6, var7, var8, var9, var10);
   }
}
