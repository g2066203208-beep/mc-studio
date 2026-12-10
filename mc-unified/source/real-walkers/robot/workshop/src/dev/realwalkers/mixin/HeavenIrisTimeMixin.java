package dev.realwalkers.mixin;

import angelgate.Gate;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="net.irisshaders.iris.uniforms.WorldTimeUniforms",remap=false)
abstract class HeavenIrisTimeMixin {
    // Complement the ordinary sun-angle hook for shader packs using the worldTime uniform directly.
    @Inject(method="getWorldDayTime()I",at=@At("RETURN"),cancellable=true,require=0)
    private static void realwalkers$showDusk(CallbackInfoReturnable<Integer> result){
        var level=Minecraft.getInstance().level;
        if(level!=null&&level.dimension().equals(Gate.HEAVEN))result.setReturnValue(12500);
    }
}
