package dev.cloudwindow;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.List;
import java.util.UUID;

import static dev.cloudwindow.ShipPortalSpan.*;

/** Vanilla GPU entry point, with the same camera offset conventions as DetachedDestination. */
final class ShipPortalLayerDraw {
    record LayerFrame(UUID owner,RenderType layer,List<ShipPortalBakedRenderer.Split> quads){
        LayerFrame{
            if(owner==null||layer.mode()!=VertexFormat.Mode.QUADS)
                throw new IllegalArgumentException("hull layer must have a stable owner and use quads");
            quads=List.copyOf(quads);
        }
    }

    /**
     * The caller must choose the side and stencil scope before entering. For a target viewed through the
     * aperture in the source camera, sceneTranslation is targetOrigin negated back into the source view.
     * This does not create a second ClientSubLevel or alter the aperture mask.
     */
    static int draw(LayerFrame frame,RenderLevelStageEvent event,Side side,V sceneTranslation){
        if(frame.quads().isEmpty())return 0;
        RenderSystem.assertOnRenderThread();
        var rawEye=event.getCamera().getPosition();
        var camera=new V(rawEye.x,rawEye.y,rawEye.z);
        var layer=frame.layer();
        try(var bytes=new ByteBufferBuilder(Math.min(layer.bufferSize(),1<<18))){
            var builder=new BufferBuilder(bytes,layer.mode(),layer.format());
            int vertices=0;
            for(var split:frame.quads())vertices+=ShipPortalBakedRenderer.emit(split,side,camera,sceneTranslation,layer.format(),builder);
            if(vertices==0)return 0;
            var data=builder.buildOrThrow();
            // VertexBuffer.upload owns and closes data, matching DetachedDestination's upload path.
            try(var buffer=new VertexBuffer(VertexBuffer.Usage.DYNAMIC)){
                layer.setupRenderState();
                try{
                    var shader=RenderSystem.getShader();
                    buffer.bind();
                    if(shader==null){data.close();return 0;}
                    buffer.upload(data);
                    buffer.drawWithShader(event.getModelViewMatrix(),event.getProjectionMatrix(),shader);
                }finally{
                    VertexBuffer.unbind();
                    layer.clearRenderState();
                }
            }
            return vertices;
        }
    }

    private ShipPortalLayerDraw(){}
}
