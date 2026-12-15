package dev.realwalkers.city;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.joml.Matrix4f;

/** Projects the active Create item model face onto the vertical, visual-only territory plane. */
final class MechanicalBoundaryRenderer {
    private MechanicalBoundaryRenderer() {}
    private static final ModelResourceLocation COG = ModelResourceLocation.inventory(
        ResourceLocation.fromNamespaceAndPath("create","cogwheel"));
    private static final float TILE = 4f; // Same nominal 4x4 block spacing as the emerald emblem.
    private static final float FACE = 3.5f;
    private static final int MAX_VISIBLE_TILES = 4096;
    private static final ModelResourceLocation EMERALD=ModelResourceLocation.inventory(ResourceLocation.withDefaultNamespace("emerald"));
    private static final class Glyph {
        final ModelResourceLocation id; final Direction face; final int r,g,b; final String label;
        BakedModel cached; List<Face> faces=List.of(); boolean logged;
        Glyph(ModelResourceLocation id,Direction face,int r,int g,int b,String label){
            this.id=id;this.face=face;this.r=r;this.g=g;this.b=b;this.label=label;
        }
    }
    private static final Glyph MECH=new Glyph(COG,Direction.UP,165,112,49,"mechanical");
    private static final Glyph FOUNDING=new Glyph(EMERALD,Direction.SOUTH,21,112,77,"qicheng");
    private record Face(float[] vertices, float order) {}
    private record Edge(CityChunkBoundary.Segment geometry, double range) {}

    /** Integrated-client resource validation; dedicated/server-only callers validate registry first. */
    static boolean hasNativeModel(ResourceLocation item) {
        var mc=Minecraft.getInstance();
        if(mc==null||mc.getModelManager()==null||mc.getItemRenderer()==null)return true;
        var stack=nativeStack(item);
        if(stack.isEmpty())return false;
        var m=mc.getItemRenderer().getModel(stack,null,null,0);
        return m!=mc.getModelManager().getMissingModel()&&(m.isCustomRenderer()||hasAnyBakedQuad(m));
    }
    private static boolean hasAnyBakedQuad(BakedModel m) {
        if(!m.getQuads(null,null,RandomSource.create(0)).isEmpty())return true;
        for(var side:Direction.values())if(!m.getQuads(null,side,RandomSource.create(0)).isEmpty())return true;
        return false;
    }
    private static net.minecraft.world.item.ItemStack nativeStack(ResourceLocation item){
        var registry=net.minecraft.core.registries.BuiltInRegistries.ITEM;
        return registry.containsKey(item)?new net.minecraft.world.item.ItemStack(registry.get(item)):net.minecraft.world.item.ItemStack.EMPTY;
    }
    private static List<Face> projectedFaces(Minecraft mc,Glyph style) {
        var manager=mc.getModelManager();
        var model=manager.getModel(style.id);
        if (style.cached==model) return style.faces;
        style.cached=model;
        style.logged=false;
        if (model==manager.getMissingModel()) return style.faces=List.of();
        var result=new ArrayList<Face>();
        Direction projection=style.face;
        if(projection==null) {
            for(var d:new Direction[]{Direction.SOUTH,Direction.UP,Direction.EAST,Direction.NORTH,Direction.WEST,Direction.DOWN}){
                if(model.getQuads(null,null,RandomSource.create(0)).stream().anyMatch(q->q.getDirection()==d)||
                    model.getQuads(null,d,RandomSource.create(0)).stream().anyMatch(q->q.getDirection()==d)){projection=d;break;}
            }
            if(projection==null)return style.faces=List.of();
        }
        var dirs=projection;
        int horizontal=(dirs==Direction.WEST||dirs==Direction.EAST)?2:0;
        int vertical=dirs.getAxis()==Direction.Axis.Y?2:1;
        int normal=3-horizontal-vertical;
        var lists=List.of(model.getQuads(null,null,RandomSource.create(0)),
            model.getQuads(null,dirs,RandomSource.create(0)));
        for (var quads:lists) for (var q:quads) {
            if (q.getDirection()!=dirs || q.getVertices().length!=32) continue;
            var a=q.getVertices();
            var p=new float[16];
            float height=0;
            for (int i=0; i<4; i++) {
                int j=i*8,k=i*4;
                p[k]=Float.intBitsToFloat(a[j+horizontal]);
                p[k+1]=(dirs.getAxis()==Direction.Axis.Y?1:-1)*Float.intBitsToFloat(a[j+vertical]);
                p[k+2]=Float.intBitsToFloat(a[j+4]);
                p[k+3]=Float.intBitsToFloat(a[j+5]);
                height+=Float.intBitsToFloat(a[j+normal])*.25f;
            }
            if (result.stream().noneMatch(f->java.util.Arrays.equals(f.vertices(),p))) result.add(new Face(p,height));
            if (result.size()>64) return style.faces=List.of();
        }
        if (result.isEmpty()) return style.faces=List.of();
        float minX=Float.POSITIVE_INFINITY,minZ=minX,maxX=Float.NEGATIVE_INFINITY,maxZ=maxX;
        for(var f:result) for(int i=0;i<16;i+=4){
            minX=Math.min(minX,f.vertices()[i]);maxX=Math.max(maxX,f.vertices()[i]);
            minZ=Math.min(minZ,f.vertices()[i+1]);maxZ=Math.max(maxZ,f.vertices()[i+1]);
        }
        float width=Math.max(maxX-minX,maxZ-minZ);
        if(!Float.isFinite(width)||width<.01f) return style.faces=List.of();
        float cx=(minX+maxX)/2,cz=(minZ+maxZ)/2;
        for(var f:result)for(int i=0;i<16;i+=4){
            f.vertices()[i]=(f.vertices()[i]-cx)/width*FACE;
            f.vertices()[i+1]=(f.vertices()[i+1]-cz)/width*FACE;
        }
        result.sort(Comparator.comparingDouble(Face::order));
        return style.faces=List.copyOf(result);
    }

    static void render(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL)return;
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.level.dimension()!=Level.OVERWORLD||mc.getSingleplayerServer()==null)return;
        var registered=FactionTerritoryRuntime.snapshot(mc.getSingleplayerServer());
        if(!registered.isEmpty()){
            for(var claim:registered){
                var config=claim.style();
                var style=styleFor(config,claim.id());
                drawBoundary(event,mc,claim.edges(),style);
            }
            return;
        }
        var flat=FlatTerritoryState.get();
        if(FactionTerritoryRuntime.authoritative(mc.getSingleplayerServer())&&flat.server()==mc.getSingleplayerServer())return;
        if(flat.server()==mc.getSingleplayerServer()) {
            for(var claim:flat.claims()){
                var style=switch(flat.styles().getOrDefault(claim.owner(),"")){
                    case "emerald" -> FOUNDING;
                    case "cogwheel" -> MECH;
                    default -> null;
                };
                if(style!=null)drawBoundary(event,mc,claim.edges(),style);
            }
            return;
        }
        var binding=MechanicalBoundaryState.get();
        if(binding.server()==mc.getSingleplayerServer()&&!binding.edges().isEmpty())drawBoundary(event,mc,binding.edges(),MECH);
    }

    private static final java.util.Map<FactionTerritoryLedger.Style,Glyph> STYLES=new java.util.LinkedHashMap<>();
    private static Glyph styleFor(FactionTerritoryLedger.Style config,String faction){
        Glyph current=STYLES.get(config);
        if(current!=null)return current;
        if(STYLES.size()>=64)STYLES.clear();
        int rgb=config.rgb();
        var loaded=new Glyph(ModelResourceLocation.inventory(ResourceLocation.parse(config.item())),
            (config.face().equals("AUTO")?null:Direction.valueOf(config.face())),rgb>>16&255,rgb>>8&255,rgb&255,faction);
        STYLES.put(config,loaded);return loaded;
    }

    private static void drawBoundary(RenderLevelStageEvent event,Minecraft mc,List<CityChunkBoundary.Segment> edges,Glyph style){
        var eye=event.getCamera().getPosition();
        double maxRange=Math.min(176,mc.options.getEffectiveRenderDistance()*16.0);
        float depth=mc.gameRenderer.getDepthFar();
        if(!Float.isFinite(depth)||depth<=0)return;
        float lower=(float)eye.y-depth,upper=(float)eye.y+depth;
        var usable=new ArrayList<Edge>();
        var frustum=event.getFrustum();
        for(var e:edges){
            double dx=Math.max(e.x()-eye.x,Math.max(0,eye.x-e.x2()));
            double dz=Math.max(e.z()-eye.z,Math.max(0,eye.z-e.z2()));
            double r=Math.hypot(dx,dz);
            if(r<maxRange && frustum.isVisible(box(e,lower,upper)))usable.add(new Edge(e,r));
        }
        if(usable.isEmpty())return;
        var glyph=projectedFaces(mc,style);
        usable.sort(Comparator.comparingDouble(Edge::range));
        var stack=new PoseStack();
        stack.mulPose(event.getModelViewMatrix());
        stack.translate(-eye.x,-eye.y,-eye.z);
        var matrix=stack.last().pose();
        var tess=Tesselator.getInstance();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        try {
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            var pane=tess.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
            for(var edge:usable){
                var e=edge.geometry();
                pane.addVertex(matrix,e.x(),lower,e.z()).setColor(style.r,style.g,style.b,36);
                pane.addVertex(matrix,e.x2(),lower,e.z2()).setColor(style.r,style.g,style.b,36);
                pane.addVertex(matrix,e.x2(),upper,e.z2()).setColor(style.r,style.g,style.b,30);
                pane.addVertex(matrix,e.x(),upper,e.z()).setColor(style.r,style.g,style.b,30);
            }
            BufferUploader.drawWithShader(pane.buildOrThrow());
            if(glyph.isEmpty()) {
                if(style.face==null)drawCustom(event,mc,stack,usable,style);
                return;
            }
            RenderSystem.setShaderTexture(0,TextureAtlas.LOCATION_BLOCKS);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            var icons=tess.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
            float by=(float)Math.floor(lower/16f)*16f;
            float scroll=TILE*(net.minecraft.Util.getMillis()%7800L)/7800f;
            int count=0;
            edgeLoop: for(var edge:usable){
                var e=edge.geometry();
                float dx=(e.x2()-e.x())/16f,dz=(e.z2()-e.z())/16f;
                int alpha=(int)net.minecraft.util.Mth.clamp(137.0-2.8*edge.range(),16,132);
                for(float y=by;y<upper;y+=16f){
                    if(!frustum.isVisible(box(e,y-2,y+18)))continue;
                    for(float b=y+scroll;b<y+16;b+=TILE) {
                        if(b<lower+FACE*.5f||b>upper-FACE*.5f)continue;
                        for(float a=TILE*.5f;a<16;a+=TILE){
                            draw(icons,matrix,glyph,e,dx,dz,a,b,alpha);
                            if(++count==MAX_VISIBLE_TILES)break edgeLoop;
                        }
                    }
                }
            }
            var pixels=icons.build();
            if(pixels!=null){
                BufferUploader.drawWithShader(pixels);
                if(!style.logged){style.logged=true;LogUtils.getLogger().info(
                    "GODONE_ITEM_SHIELD_DRAW faction={} model={} faces={} tiles={} repeat_blocks=4 visual_only=true",
                    style.label,style.id,glyph.size(),count);}
            }
        } finally {
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1,1,1,1);
            RenderSystem.depthMask(true);
        }
    }

    /** Natively rendered custom item e.g. a dynamic block item whose baked quad list is empty. */
    private static void drawCustom(RenderLevelStageEvent event,Minecraft mc,PoseStack stack,List<Edge> edges,Glyph style){
        var item=nativeStack(style.id.id());
        if(item.isEmpty())return;
        var model=mc.getItemRenderer().getModel(item,mc.level,null,0);
        if(model==mc.getModelManager().getMissingModel()||(!model.isCustomRenderer()&&!hasAnyBakedQuad(model)))return;
        try(var storage=new ByteBufferBuilder(32*1024)){
        var buffer=MultiBufferSource.immediate(storage);
        // Flush only our immediate batch, not Minecraft’s shared terrain buffers.
        int submitted=0;
        float base=(float)Math.floor(event.getCamera().getPosition().y/4f)*4f;
        for(var edge:edges){
            if(edge.range()>30||submitted>=30)break;
            var e=edge.geometry();
            for(float y=base-12;y<=base+12&&submitted<30;y+=4)
                for(int i=2;i<16&&submitted<30;i+=4){
                    float k=i/16f;
                    double x=e.x()+(e.x2()-e.x())*k,z=e.z()+(e.z2()-e.z())*k;
                    if(!event.getFrustum().isVisible(new AABB(x-2,y-2,z-2,x+2,y+2,z+2)))continue;
                    stack.pushPose();
                    stack.translate(x,y,z);
                    if(e.x()==e.x2())stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(90));
                    stack.scale(FACE,FACE,FACE*.12f);
                    mc.getItemRenderer().renderStatic(item,net.minecraft.world.item.ItemDisplayContext.FIXED,0x00F000F0,
                        net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,stack,buffer,mc.level,0);
                    stack.popPose();submitted++;
                }
        }
        buffer.endBatch();
        if(submitted>0&&!style.logged){
            style.logged=true;LogUtils.getLogger().info("GODONE_ITEM_SHIELD_NATIVE_CUSTOM faction={} model={} tiles={}",style.label,style.id,submitted);
        }
        }
    }
    private static AABB box(CityChunkBoundary.Segment e,float low,float high){
        return new AABB(e.x()-.02,low,e.z()-.02,e.x2()+.02,high,e.z2()+.02);
    }

    private static void draw(VertexConsumer out,Matrix4f matrix,List<Face> glyph,
                             CityChunkBoundary.Segment e,float dx,float dz,float a,float b,int alpha){
        for(var face:glyph) {
            var p=face.vertices();
            for(int k=0; k<16; k+=4){
                float x=a+p[k];
                out.addVertex(matrix,e.x()+dx*x,b-p[k+1],e.z()+dz*x)
                    .setUv(p[k+2],p[k+3]).setColor(255,255,255,alpha);
            }
        }
    }
}
