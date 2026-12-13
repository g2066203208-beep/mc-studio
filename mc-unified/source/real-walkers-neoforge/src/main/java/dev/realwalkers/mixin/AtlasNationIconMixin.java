package dev.realwalkers.mixin;

import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Route only Godone's emerald pin to the active vanilla item sprite, without copying game assets. */
@Pseudo
@Mixin(targets = "dev.tysontheember.embersatlas.client.marker.MarkerIcons", remap = false)
public abstract class AtlasNationIconMixin {
    private static final ResourceLocation GODONE_EMERALD = ResourceLocation.parse("realwalkers:nation_emerald");
    private static final ResourceLocation GODONE_EMERALD_TEXTURE = ResourceLocation.parse("minecraft:textures/item/emerald.png");

    @Inject(method = "texture(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/resources/ResourceLocation;",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void godone$mapEmerald(ResourceLocation id, CallbackInfoReturnable<ResourceLocation> cb) {
        if (GODONE_EMERALD.equals(id)) cb.setReturnValue(GODONE_EMERALD_TEXTURE);
    }
}
