package dev.cloudwindow.mixin.sablehandoff;

import dev.cloudwindow.SableOccupiedScenePrewarm;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets="dev.cloudwindow.NativeCloud",remap=false)
abstract class NativeCloudOccupiedSceneReadyMixin {
    // The lambda target is already on the server executor, and the native handler still handles its own gates.
    @Inject(method="lambda$packets$4",at=@At("HEAD"),require=1)
    private static void shipPortal$onOccupiedSceneReady(IPayloadContext context,@Coerce Object ready,CallbackInfo ci){
        SableOccupiedScenePrewarm.acknowledge(context.player(),ready);
    }
}
