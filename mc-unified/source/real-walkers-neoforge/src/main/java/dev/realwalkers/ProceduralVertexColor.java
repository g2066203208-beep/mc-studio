package dev.realwalkers;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Neutral shader input for geometry whose colors are supplied entirely by vertices. */
final class ProceduralVertexColor {
    static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("realwalkers", "procedural/opaque_white");
    private static DynamicTexture registered;

    private ProceduralVertexColor() {}

    /** Called on the render thread; no resource-pack image or file lookup. */
    static void prepare() {
        var manager = Minecraft.getInstance().getTextureManager();
        if (registered != null && manager.getTexture(WHITE, null) == registered) return;
        var pixel = new NativeImage(1, 1, false);
        pixel.setPixelRGBA(0, 0, 0xFFFFFFFF);
        var generated = new DynamicTexture(pixel);
        manager.register(WHITE, generated);
        registered = generated;
    }
}
