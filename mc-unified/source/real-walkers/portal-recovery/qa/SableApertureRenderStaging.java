package dev.cloudwindow;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.render.SubLevelRenderer;
import dev.ryanhcode.sable.sublevel.render.dispatcher.VanillaSubLevelRenderDispatcher;
import dev.ryanhcode.sable.sublevel.render.vanilla.VanillaChunkedSubLevelRenderData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.opengl.GL11;
import java.util.ArrayList;
import java.util.List;

import static dev.cloudwindow.ShipPortalSpan.*;

/** Optional vanilla solid-only QA hook. All inputs, reservations and draws are render-thread/frame local. */
public final class SableApertureRenderStaging {
    static final boolean ENABLED=Boolean.getBoolean("nativecloud.sableApertureBakedVanillaQA");
    private static Claim frame;
    record UploadKey(Object sourceLevel,net.minecraft.core.BlockPos pane,boolean upward,java.util.UUID hull){}
    private static final ShipPortalRenderLease<UploadKey,ShipPortalLayerDraw.Session> UPLOADS=
        new ShipPortalRenderLease<>(key->new ShipPortalLayerDraw.Session(key.hull()),
            ShipPortalLayerDraw.Session::close);
    private static final V ZERO=new V(0,0,0);

    private static final class CurrentPreview {
        static final java.lang.invoke.VarHandle FIELD=find();
        static java.lang.invoke.VarHandle find(){
            try{return java.lang.invoke.MethodHandles.privateLookupIn(PreviewClient.class,java.lang.invoke.MethodHandles.lookup())
                .findStaticVarHandle(PreviewClient.class,"current",Preview.class);}
            catch(ReflectiveOperationException|RuntimeException|LinkageError missing){return null;}
        }
    }
    static Preview currentPreview(){return CurrentPreview.FIELD==null?null:(Preview)CurrentPreview.FIELD.get();}

    static void reset(){
        frame=null;if(!ENABLED)return;
        if(Minecraft.getInstance().level==null){UPLOADS.clear();return;}
        UPLOADS.nextFrame();
    }
    public static Iterable<ClientSubLevel> reserve(Iterable<ClientSubLevel> current,RenderType layer,double x,double y,double z,float partial){
        if(!ENABLED||frame!=null||layer!=RenderType.solid()||ModList.get().isLoaded("iris")||ModList.get().isLoaded("sodium")
            ||net.minecraft.client.renderer.GameRenderer.getRendertypeSolidShader()==null||SubLevelRenderer.getDispatcher().getClass()!=VanillaSubLevelRenderDispatcher.class)return current;
        var mc=Minecraft.getInstance();
        Preview preview=currentPreview();
        // A server-announced OPEN preview is public. Team checks belong to
        // intact pane discovery/breaking, not to viewing ships through an open aperture.
        if(preview==null||!preview.open()||mc.level==null||mc.player==null
            ||SceneClient.preparedFor(preview)==null||!stencilAvailable(mc.getMainRenderTarget()))return current;
        if(preview.upward()!=mc.level.dimension().equals(net.minecraft.world.level.Level.OVERWORLD))return current;
        var pane=preview.pane();
        double px=pane.getX()+.5,py=pane.getY()+.124,pz=pane.getZ()+.5;
        if((x-px)*(x-px)+(y-py)*(y-py)+(z-pz)*(z-pz)>225)return current;
        double ty=preview.upward()?127.125:Math.ceil(preview.targetY())+.125;
        var offset=new V(preview.targetX()-px,ty-py,preview.targetZ()-pz);
        var gate=new Aperture(Axis.Y,py,preview.upward()?1:-1,offset);
        List<ClientSubLevel> retained=new ArrayList<>();
        ClientSubLevel candidate=null;
        for(var hull:current){
            retained.add(hull);
            if(hull.getRenderData() instanceof VanillaChunkedSubLevelRenderData){
                var b=hull.boundingBox();
                if(b.minY()<py&&b.maxY()>py&&b.minX()<px+.5&&b.maxX()>px-.5&&b.minZ()<pz+.5&&b.maxZ()>pz-.5){
                    if(candidate!=null)return current; // do not choose between multiple overlapping ships
                    candidate=hull;
                }
            }
        }
        if(candidate==null)return current;
        try{
            var captured=SablePortalBakedBridge.capture(candidate,partial,mc.getBlockRenderer(),gate).orElse(null);
            if(captured==null||!captured.entirelyBakedStaticOpaque()||captured.layers().size()!=1||captured.layers().getFirst().layer()!=layer)return current;
            var pieces=captured.layers().getFirst();
            if(!hasBoth(pieces))return current;
            var key=new UploadKey(mc.level,pane.immutable(),preview.upward(),pieces.owner());
            frame=new Claim(preview,SceneClient.preparedFor(preview),pieces,ZERO.minus(offset),key);
            retained.remove(candidate);
            return List.copyOf(retained);
        }catch(LinkageError|RuntimeException ex){
            return current; // backend or bake mismatches must not suppress native geometry
        }
    }

    static boolean hasBoth(ShipPortalLayerDraw.LayerFrame pieces){
        return pieces.quads().stream().anyMatch(s->s.source().size()>=3)
            &&pieces.quads().stream().anyMatch(s->s.target().size()>=3);
    }
    static boolean stencilAvailable(RenderTarget target){
        return target.isStencilEnabled()&&GL11.glGetInteger(36006)==target.frameBufferId&&!GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
    }
    public static void beforeMask(RenderLevelStageEvent event,Object scene,Object preview){
        var c=frame;
        if(c==null||c.scene!=scene||c.preview!=preview||!stencilAvailable(Minecraft.getInstance().getMainRenderTarget()))return;
        source(c,event);
    }
    public static void insideMask(RenderLevelStageEvent event,Object scene,double dx,double dy,double dz){
        var c=frame;
        if(c==null||c.scene!=scene||!c.source||c.target||!GL11.glIsEnabled(GL11.GL_STENCIL_TEST)
            ||GL11.glGetInteger(GL11.GL_STENCIL_FUNC)!=GL11.GL_EQUAL
            ||GL11.glGetInteger(GL11.GL_STENCIL_REF)!=128||GL11.glGetInteger(GL11.GL_STENCIL_VALUE_MASK)!=128
            ||!sameTranslation(c.translation,dx,dy,dz))return;
        target(c,event);
    }
    static boolean sameTranslation(V expected,double x,double y,double z){
        return Math.abs(expected.x()-x)<1e-7&&Math.abs(expected.y()-y)<1e-7&&Math.abs(expected.z()-z)<1e-7;
    }
    static void finish(RenderLevelStageEvent event){
        var c=frame;
        frame=null;
        if(c==null||event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL)return;
        // No stencil was available in the actual aperture pass: reconstruct just the missing
        // polygons in the ordinary world, never replay Minecraft's full native hull on top.
        source(c,event);
        target(c,event);
    }
    private static void source(Claim c,RenderLevelStageEvent e){
        if(!c.source)c.source=UPLOADS.use(c.uploadKey).draw(c.layer,e,Side.SOURCE,ZERO)>0;
    }
    private static void target(Claim c,RenderLevelStageEvent e){
        if(!c.target)c.target=UPLOADS.use(c.uploadKey).draw(c.layer,e,Side.TARGET,c.translation)>0;
    }
    static final class Claim {
        final Preview preview;final DetachedDestination scene;final ShipPortalLayerDraw.LayerFrame layer;final V translation;final UploadKey uploadKey;
        boolean source,target;
        Claim(Preview preview,DetachedDestination scene,ShipPortalLayerDraw.LayerFrame layer,V translation,UploadKey uploadKey){
            this.preview=preview;this.scene=scene;this.layer=layer;this.translation=translation;this.uploadKey=uploadKey;
        }
    }
}
