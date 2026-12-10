package dev.realwalkers.mixin;

import net.minecraft.world.entity.player.Player;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value=angelgate.Gate.class,remap=false)
abstract class AngelGateSpeciesMixin {
    @Shadow @Final @Mutable public static int ALTITUDE;
    @Unique private static final Integer realwalkers$override = Integer.getInteger("angelgate.altitude");

    @ModifyConstant(method="<clinit>",constant=@Constant(intValue=96))
    private static int realwalkers$vanillaCeiling(int old){return 319;}

    @Unique private static void realwalkers$updateCeiling(net.minecraft.server.MinecraftServer server){
        if(realwalkers$override==null)ALTITUDE=server.overworld().getMaxBuildHeight()-1;
    }

    @Inject(method="setup",at=@At("HEAD"))
    private static void realwalkers$setupAtCeiling(net.minecraft.commands.CommandSourceStack source,CallbackInfoReturnable<Integer> unused){
        realwalkers$updateCeiling(source.getServer());
    }

    @Inject(method="timer",at=@At("HEAD"))
    private static void realwalkers$keepCeiling(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event,CallbackInfo unused){
        realwalkers$updateCeiling(event.getServer());
    }

    // Gate.timer's first angel() check belongs to its old auto-flight loop.
    // Current flight is owned by AngelPlayerRanks and requires two wings.
    @WrapOperation(method="timer",at=@At(value="INVOKE",target="Langelgate/Gate;angel(Lnet/minecraft/world/entity/player/Player;)Z",ordinal=0,remap=false))
    private static boolean realwalkers$disableLegacyFlight(Player player,Operation<Boolean> original){
        return false;
    }
}
