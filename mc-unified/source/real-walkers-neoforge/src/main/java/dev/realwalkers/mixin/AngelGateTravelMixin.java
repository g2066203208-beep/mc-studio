package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(
   targets = {"dev.cloudwindow.NativeCloud"},
   remap = false
)
abstract class AngelGateTravelMixin {
   @WrapOperation(
      method = {"tick"},
      at = {@At(
         value = "FIELD",
         target = "Ldev/cloudwindow/NativeCloud;CROSS_TEST:Z",
         opcode = 178,
         ordinal = 1,
         remap = false
      )}
   )
   private static boolean realwalkers$enablePlayerTravel(Operation<Boolean> var0) {
      return !Boolean.getBoolean("realwalkers.angelgate.previewOnly");
   }
}
