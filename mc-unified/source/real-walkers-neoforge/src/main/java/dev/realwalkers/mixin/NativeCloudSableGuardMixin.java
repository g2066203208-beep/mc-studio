package dev.realwalkers.mixin;

import java.util.UUID;
import net.minecraft.server.players.PlayerList;
import dev.cloudwindow.SableAttachmentGuard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets="dev.cloudwindow.NativeCloud",remap=false)
abstract class NativeCloudSableGuardMixin {
    @Inject(method="canUseLooseGate",at=@At("RETURN"),cancellable=true,require=1)
    private static void realwalkers$protectLooseAttachment(Entity entity,CallbackInfoReturnable<Boolean> callback){
        if(callback.getReturnValueZ()&&!SableAttachmentGuard.allowCrossing(entity,"aperture-loose"))
            callback.setReturnValue(false);
    }

    // An attached owner must not enter the player traversal branch. The
    // aperture stays open; the independent loose-entity branch still runs.
    @Redirect(method="tick",require=1,at=@At(value="INVOKE",
        target="Lnet/minecraft/server/players/PlayerList;getPlayer(Ljava/util/UUID;)Lnet/minecraft/server/level/ServerPlayer;"))
    private static ServerPlayer realwalkers$protectPlayerAttachment(PlayerList list,UUID owner){
        var player=list.getPlayer(owner);
        return player==null||SableAttachmentGuard.allowCrossing(player,"aperture-player") ? player : null;
    }
}
