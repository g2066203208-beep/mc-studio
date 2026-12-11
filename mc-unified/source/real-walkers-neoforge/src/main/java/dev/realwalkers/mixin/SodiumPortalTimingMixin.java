package dev.realwalkers.mixin;

import dev.cloudwindow.PortalSwitchTiming;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets="net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer",remap=false)
abstract class SodiumPortalTimingMixin {
    @Inject(method="setLevel",at=@At("HEAD"),require=0)
    private void realwalkers$beforeWorld(CallbackInfo callback){
        PortalSwitchTiming.begin(PortalSwitchTiming.Phase.SODIUM_WORLD);
    }
    @Inject(method="setLevel",at=@At("RETURN"),require=0)
    private void realwalkers$afterWorld(CallbackInfo callback){
        PortalSwitchTiming.end(PortalSwitchTiming.Phase.SODIUM_WORLD);
    }
}
