package dev.cloudwindow;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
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
final class PortalCloudSheetQa implements AutoCloseable {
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
    private VertexBuffer vertices;
    private record Stamp(float u,float v,float y,int r,int g,int b){}
    private Stamp stamp;
    boolean draw(RenderLevelStageEvent event,double targetX,double targetY,double targetZ,float height,long tick,Vec3 color){
        if(!Float.isFinite(height)||!Double.isFinite(targetY)||Math.abs(height-targetY)<.2)return false;
        double wrap=TILE*TEXTURE_EDGE;
        float u=(float)(positiveMod(targetX + tick*DRIFT,wrap)/wrap);
        float v=(float)(positiveMod(targetZ+3.96,wrap)/wrap);
        float uv=(float)(HALF_SPAN/wrap), p=(float)HALF_SPAN, y=(float)(height+.33-targetY);
        int red=channel(color.x),green=channel(color.y),blue=channel(color.z),alpha=204;
        var signature=new Stamp(u,v,y,red,green,blue);
        if(!signature.equals(stamp)){
            if(vertices==null)vertices=new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
            // Match terrain projection: submit camera-relative vertices and apply the stage camera exactly once.
            var buf=Tesselator.getInstance().begin(Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
            buf.addVertex(-p,y,-p).setUv(u-uv,v-uv).setColor(red,green,blue,alpha);
            buf.addVertex(-p,y,p).setUv(u-uv,v+uv).setColor(red,green,blue,alpha);
            buf.addVertex(p,y,p).setUv(u+uv,v+uv).setColor(red,green,blue,alpha);
            buf.addVertex(p,y,-p).setUv(u+uv,v-uv).setColor(red,green,blue,alpha);
            vertices.bind();
            try{vertices.upload(buf.buildOrThrow());}finally{VertexBuffer.unbind();}
            stamp=signature;
        }
        SHEET.setupRenderState();
        try{
            var shader=RenderSystem.getShader();
            if(shader==null)return false;
            vertices.bind();vertices.drawWithShader(event.getModelViewMatrix(),event.getProjectionMatrix(),shader);
        }finally{VertexBuffer.unbind();SHEET.clearRenderState();}
        return true;
    }
    @Override public void close(){if(vertices!=null){vertices.close();vertices=null;stamp=null;}}
    private static int channel(double x){return (int)Math.round(Math.clamp(x,0,1)*255);}
    private static double positiveMod(double x,double n){return x-n*Math.floor(x/n);}
    PortalCloudSheetQa(){}
}
