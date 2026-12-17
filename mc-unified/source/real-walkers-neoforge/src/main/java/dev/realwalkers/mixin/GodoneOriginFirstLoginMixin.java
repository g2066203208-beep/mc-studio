package dev.realwalkers.mixin;

import dev.realwalkers.GodoneOriginSpawn;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Choose the correct initial dimension before vanilla constructs its first login packet. */
@Mixin(PlayerList.class)
abstract class GodoneOriginFirstLoginMixin {
    @Redirect(method="placeNewPlayer",at=@At(value="INVOKE",
        target="Lnet/minecraft/server/players/PlayerList;load(Lnet/minecraft/server/level/ServerPlayer;)Ljava/util/Optional;"),require=1)
    private Optional<CompoundTag> godone$firstLogin(PlayerList players,ServerPlayer player){
        return GodoneOriginSpawn.firstLogin(player,players.load(player));
    }
}
