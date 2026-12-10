package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets="dev.cloudwindow.NativeCloud",remap=false)
abstract class AngelGateTravelMixin {
    /** Keep the first flag read for loose entities; enable only the ready-checked player transfer. */
    @WrapOperation(method="tick",at=@At(value="FIELD",
        target="Ldev/cloudwindow/NativeCloud;CROSS_TEST:Z",opcode=Opcodes.GETSTATIC,ordinal=1,remap=false))
    private static boolean realwalkers$enablePlayerTravel(Operation<Boolean> previous){
        return !Boolean.getBoolean("realwalkers.angelgate.previewOnly");
    }
}
