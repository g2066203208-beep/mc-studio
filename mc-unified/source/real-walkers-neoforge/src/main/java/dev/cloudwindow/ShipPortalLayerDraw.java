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
        try(var preview=new Session(frame.owner())){
            return preview.draw(frame,event,side,sceneTranslation);
        }
    }
    /** Render-thread resources are reused per crossing and released when that crossing or level closes. */
    static final class Session implements AutoCloseable {
        private static final int MAX_LAYERS=8;
        private final UUID owner;
        private final java.util.Map<RenderType,Upload> layers=new java.util.IdentityHashMap<>();
        private boolean closed;
        Session(UUID owner){this.owner=java.util.Objects.requireNonNull(owner);}
        int draw(LayerFrame frame,RenderLevelStageEvent event,Side side,V sceneTranslation){
            if(closed||!owner.equals(frame.owner()))throw new IllegalStateException("wrong crossing render resource owner");
            if(frame.quads().isEmpty())return 0;
            RenderSystem.assertOnRenderThread();
            var layer=frame.layer();
            var buffers=layers.get(layer);
            if(buffers==null){
                if(layers.size()>=MAX_LAYERS)return 0;
                buffers=new Upload(layer);
                layers.put(layer,buffers);
            }
            var rawEye=event.getCamera().getPosition();
            var camera=new V(rawEye.x,rawEye.y,rawEye.z);
            buffers.bytes.clear();
            var builder=new BufferBuilder(buffers.bytes,layer.mode(),layer.format());
            int vertices=0;
            for(var split:frame.quads())
                vertices+=ShipPortalBakedRenderer.emit(split,side,camera,sceneTranslation,layer.format(),builder);
            if(vertices==0)return 0;
            var data=builder.buildOrThrow();
            layer.setupRenderState();
            try{
                var shader=RenderSystem.getShader();
                buffers.buffer.bind();
                if(shader==null){data.close();return 0;}
                buffers.buffer.upload(data);
                buffers.buffer.drawWithShader(event.getModelViewMatrix(),event.getProjectionMatrix(),shader);
            }finally{
                VertexBuffer.unbind();
                layer.clearRenderState();
            }
            return vertices;
        }
        @Override public void close(){
            if(closed)return;
            if(!layers.isEmpty())RenderSystem.assertOnRenderThread();
            closed=true;
            for(var upload:layers.values())upload.close();
            layers.clear();
        }
    }
    private static final class Upload implements AutoCloseable {
        final ByteBufferBuilder bytes;
        final VertexBuffer buffer;
        Upload(RenderType type){
            bytes=new ByteBufferBuilder(Math.min(type.bufferSize(),1<<18));
            try{buffer=new VertexBuffer(VertexBuffer.Usage.DYNAMIC);}
            catch(RuntimeException|Error e){bytes.close();throw e;}
        }
        @Override public void close(){try{buffer.close();}finally{bytes.close();}}
    }

    private ShipPortalLayerDraw(){}
}
