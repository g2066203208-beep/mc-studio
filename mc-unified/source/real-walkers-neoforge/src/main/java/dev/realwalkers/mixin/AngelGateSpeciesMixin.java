package dev.realwalkers.mixin;

import angelgate.Gate;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.tick.ServerTickEvent.Post;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(
   value = {Gate.class},
   remap = false
)
abstract class AngelGateSpeciesMixin {
   @Shadow
   @Final
   @Mutable
   public static int ALTITUDE;
   @Unique
   private static final Integer realwalkers$override = Integer.getInteger("angelgate.altitude");

   @ModifyConstant(
      method = {"<clinit>"},
      constant = {@Constant(
         intValue = 96
      )}
   )
   private static int realwalkers$vanillaCeiling(int var0) {
      return 319;
   }

   @Unique
   private static void realwalkers$updateCeiling(MinecraftServer var0) {
      if (realwalkers$override == null) {
         ALTITUDE = var0.overworld().getMaxBuildHeight() - 1;
      }
   }

   @Inject(
      method = {"setup"},
      at = {@At("HEAD")}
   )
   private static void realwalkers$setupAtCeiling(CommandSourceStack var0, CallbackInfoReturnable<Integer> var1) {
      realwalkers$updateCeiling(var0.getServer());
   }

   @Inject(
      method = {"timer"},
      at = {@At("HEAD")}
   )
   private static void realwalkers$keepCeiling(Post var0, CallbackInfo var1) {
      realwalkers$updateCeiling(var0.getServer());
   }

   @WrapOperation(
      method = {"timer"},
      at = {@At(
         value = "INVOKE",
         target = "Langelgate/Gate;angel(Lnet/minecraft/world/entity/player/Player;)Z",
         ordinal = 0,
         remap = false
      )}
   )
   private static boolean realwalkers$disableLegacyFlight(Player var0, Operation<Boolean> var1) {
      return false;
   }
}
