package dev.realwalkers.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.realwalkers.territory.AtlasNationPinStyle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Keeps Atlas's palette, sprites and layout while giving sovereign pins visual priority. */
@Pseudo
@Mixin(targets = "dev.tysontheember.embersatlas.client.worldmap.WorldMapScreen", remap = false)
public abstract class AtlasNationMapScaleMixin {
    @Unique private static final String GODONE_ICON_DRAW =
        "Ldev/tysontheember/embersatlas/client/marker/MarkerIcons;draw(Lnet/minecraft/client/gui/GuiGraphics;Ldev/tysontheember/embersatlas/marker/Marker;FFF)V";

    @ModifyArgs(method = {"drawMarkers", "drawHovered"}, at = @At(value = "INVOKE", target = GODONE_ICON_DRAW), require = 2)
    private void godone$mapNation(Args args) {
        float size = args.get(4);
        args.set(4, AtlasNationPinStyle.nationSize(args.get(1), size));
    }

    @ModifyVariable(method = "markerAt", at = @At("LOAD"), index = 6, require = 0)
    private float godone$mapNationHitRadius(float radius, @Local(index = 9) Object marker) {
        return 1.0f + AtlasNationPinStyle.nationSize(marker, (radius - 1.0f) * 2.0f) * 0.5f;
    }

    @ModifyArg(method = "drawMarkers", at = @At(value = "INVOKE",
        target = "Ldev/tysontheember/embersatlas/client/worldmap/WorldMapScreen;drawLabel(Lnet/minecraft/client/gui/GuiGraphics;Ljava/lang/String;FF)V"),
        index = 3, require = 0)
    private float godone$mapNationLabel(float y, @Local(index = 3) float size, @Local(index = 7) Object marker) {
        return y + (AtlasNationPinStyle.nationSize(marker, size) - size) * 0.5f;
    }
}
