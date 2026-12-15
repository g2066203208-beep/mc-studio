package dev.realwalkers.city;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Displays the coarse survey result distinctly from actual constructed pavement. */
final class CityExpansionOverlay {
    private CityExpansionOverlay(){}
    private static boolean logged;
    static void render(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL)return;
        var data=CityExpansionRuntime.snapshot();
        if(data==null||data.road().size()<2)return;
        Vec3 eye=event.getCamera().getPosition();
        var stack=new PoseStack();stack.mulPose(event.getModelViewMatrix());stack.translate(-eye.x,-eye.y,-eye.z);
        var m=stack.last().pose();
        RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();RenderSystem.enableDepthTest();RenderSystem.depthMask(false);RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        try{
            var mesh=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            int n=0;
            for(int i=1;i<data.road().size();i++){
                var a=data.road().get(i-1);var b=data.road().get(i);
                if(Math.abs(a.x()-eye.x)>230||Math.abs(a.z()-eye.z)>230)continue;
                double dx=b.x()-a.x(),dz=b.z()-a.z(),len=Math.hypot(dx,dz);
                if(len<.0001)continue;
                float u=(float)(dz*.72/len),v=(float)(-dx*.72/len);
                mesh.addVertex(m,(float)a.x()-u,(float)a.y()+.12f,(float)a.z()-v).setColor(224,190,119,196);
                mesh.addVertex(m,(float)a.x()+u,(float)a.y()+.12f,(float)a.z()+v).setColor(224,190,119,196);
                mesh.addVertex(m,(float)b.x()+u,(float)b.y()+.12f,(float)b.z()+v).setColor(224,190,119,196);
                mesh.addVertex(m,(float)b.x()-u,(float)b.y()+.12f,(float)b.z()-v).setColor(224,190,119,196);
                n++;
            }
            var built=mesh.build();
            if(built!=null){
                BufferUploader.drawWithShader(built);
                if(!logged){logged=true;com.mojang.logging.LogUtils.getLogger().info("GODONE_INTERCITY_ROAD_PREVIEW segments={} no_paving=true",n);}
            }
        } finally {RenderSystem.enableCull();RenderSystem.depthMask(true);RenderSystem.disableBlend();RenderSystem.setShaderColor(1,1,1,1);}
    }
}
