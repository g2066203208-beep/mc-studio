package dev.cloudwindow;

import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Visual QA: native Overworld cloud texture, placement and drift, using the aperture's own color/depth target.
 * Tests the flat/fast cloud path only. Never a proxy for volumetric shader clouds. */
final class PortalCloudSheetQa {
    private static final double HALF_SPAN=768, TILE=12, TEXTURE_EDGE=256, DRIFT=.03;
    private static final RenderType SHEET=RenderType.create("native_cloud_target_aperture_qa",
        DefaultVertexFormat.POSITION_TEX_COLOR,Mode.QUADS,256,false,true,RenderType.CompositeState.builder()
            .setShaderState(new RenderStateShard.ShaderStateShard(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader))
            .setTextureState(new RenderStateShard.TextureStateShard(
                ResourceLocation.withDefaultNamespace("textures/environment/clouds.png"),false,false))
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
            .setCullState(RenderStateShard.NO_CULL)
            .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
            .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
            .createCompositeState(false));
    static boolean draw(RenderLevelStageEvent event,double targetX,double targetY,double targetZ,float height,long tick,Vec3 color){
        if(!Float.isFinite(height)||!Double.isFinite(targetY)||Math.abs(height-targetY)<.2)return false;
        double wrap=TILE*TEXTURE_EDGE;
        float u=(float)(positiveMod(targetX + tick*DRIFT,wrap)/wrap);
        float v=(float)(positiveMod(targetZ+3.96,wrap)/wrap);
        float uv=(float)(HALF_SPAN/wrap), p=(float)HALF_SPAN, y=(float)(height+.33-targetY);
        var m=event.getModelViewMatrix();
        var buf=Tesselator.getInstance().begin(Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
        int red=channel(color.x),green=channel(color.y),blue=channel(color.z),alpha=204;
        buf.addVertex(m,-p,y,-p).setUv(u-uv,v-uv).setColor(red,green,blue,alpha);
        buf.addVertex(m,-p,y,p).setUv(u-uv,v+uv).setColor(red,green,blue,alpha);
        buf.addVertex(m,p,y,p).setUv(u+uv,v+uv).setColor(red,green,blue,alpha);
        buf.addVertex(m,p,y,-p).setUv(u+uv,v-uv).setColor(red,green,blue,alpha);
        SHEET.setupRenderState();
        try{BufferUploader.drawWithShader(buf.buildOrThrow());}
        finally{SHEET.clearRenderState();}
        return true;
    }
    private static int channel(double x){return (int)Math.round(Math.clamp(x,0,1)*255);}
    private static double positiveMod(double x,double n){return x-n*Math.floor(x/n);}
    private PortalCloudSheetQa(){}
}
