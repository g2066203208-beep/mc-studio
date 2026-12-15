package dev.realwalkers.city;

import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** NeoForge client feature; uses Minecraft’s own active forcefield resource, never bundled. */
public final class CityBoundaryRenderer {
    private CityBoundaryRenderer(){}
    public static void register(){
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(CityBoundaryRenderer::render);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(MechanicalBoundaryRenderer::render);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(CityExpansionOverlay::render);
    }
    /** Coordinates for first-person inspection; read only, selected from the current generated plan. */
    public static java.util.List<CityChunkBoundary.Segment> activeEdges(){
        return CityBoundaryState.snapshot().foundingCity().stream().map(CityBoundaryState.EmblemEdge::segment).toList();
    }
    private static void render(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL || CityBoundaryState.snapshot().foundingCity().isEmpty())return;
        var eye=event.getCamera().getPosition();
        var stack=new com.mojang.blaze3d.vertex.PoseStack();
        stack.mulPose(event.getModelViewMatrix());
        stack.translate(-eye.x,-eye.y,-eye.z);
        var surfaces=CityBoundaryState.snapshot();
        drawEmeraldBorder(stack,eye,event.getFrustum(),surfaces.foundingCity());
    }
        private static final net.minecraft.resources.ResourceLocation EMERALD_PATTERN=
            net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/item/emerald.png");
        private static boolean logged=false;
        private static double distance(CityChunkBoundary.Segment e, double x, double z) {
            double dx=x-net.minecraft.util.Mth.clamp(x,e.x(),e.x2());
            double dz=z-net.minecraft.util.Mth.clamp(z,e.z(),e.z2());
            return Math.hypot(dx,dz);
        }
    // Four larger motifs per sixteen-block side, with room between the emeralds.
    private static final float TILE=4f;
    private static final float U0=1f/16f, U1=15f/16f, V0=0f, V1=1f;
    private static void drawEmeraldBorder(com.mojang.blaze3d.vertex.PoseStack stack,
         net.minecraft.world.phys.Vec3 eye,net.minecraft.client.renderer.culling.Frustum frustum,java.util.List<CityBoundaryState.EmblemEdge> all){
        var mc=net.minecraft.client.Minecraft.getInstance();
        double range=Math.min(176,mc.options.getEffectiveRenderDistance()*16.0);
        var edges=all.stream().filter(e->distance(e.segment(),eye.x,eye.z)<range).toList();
        if(edges.isEmpty())return;
        // As in the vanilla world-border renderer, extend up and down by camera far depth.
        float depth=mc.gameRenderer.getDepthFar();
        float lower=(float)eye.y-depth,upper=(float)eye.y+depth;
        var m=stack.last().pose();
        var tess=com.mojang.blaze3d.vertex.Tesselator.getInstance();
        var quad=com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS;
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
        com.mojang.blaze3d.systems.RenderSystem.depthMask(false);
        com.mojang.blaze3d.systems.RenderSystem.disableCull();
        try {
            // Continuous quiet membrane: transparent background makes the boundary readable.
            com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
            var pane=tess.begin(quad,com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            for(var edge:edges){
                var e=edge.segment();float floor=lower,top=upper;
                pane.addVertex(m,e.x(),floor,e.z()).setColor(21,112,77,36);
                pane.addVertex(m,e.x2(),floor,e.z2()).setColor(21,112,77,36);
                pane.addVertex(m,e.x2(),top,e.z2()).setColor(21,112,77,30);
                pane.addVertex(m,e.x(),top,e.z()).setColor(21,112,77,30);
            }
            com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(pane.buildOrThrow());
            com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0,EMERALD_PATTERN);
            com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader);
            com.mojang.blaze3d.systems.RenderSystem.setShaderColor(.87f,.94f,.89f,1f);
            var icon=tess.begin(quad,com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX_COLOR);
            long ms=net.minecraft.Util.getMillis();
            float horizontal=TILE*(ms%6400L)/6400f,vertical=TILE*(ms%7800L)/7800f;
            for(var edge:edges){
                var e=edge.segment();float dx=(e.x2()-e.x())/16f,dz=(e.z2()-e.z())/16f;
                float shift=e.uvSign()>0?horizontal:(TILE-horizontal)%TILE;
                // Fade distant layers to keep overlapping faces from looking like extra mosaic detail.
                int opacity=(int)net.minecraft.util.Mth.clamp(137.0-2.8*distance(e,eye.x,eye.z),16,132);
                float baseY=(float)Math.floor(lower/16f)*16f;
                for(float slice=baseY;slice<upper;slice+=16f){
                    float sliceLo=Math.max(lower,slice),sliceHi=Math.min(upper,slice+16f);
                    if(sliceHi<=sliceLo)continue;
                    if(!frustum.isVisible(new net.minecraft.world.phys.AABB(
                        e.x()-.02,sliceLo,e.z()-.02,e.x2()+.02,sliceHi,e.z2()+.02)))continue;
                    for(float x=shift-TILE;x<16;x+=TILE){
                        float a=Math.max(0,x),b=Math.min(16,x+TILE);
                        if(b-a<.0001f)continue;
                        float ul=U0+(U1-U0)*(a-x)/TILE,ur=U0+(U1-U0)*(b-x)/TILE;
                        for(float y=slice+vertical-TILE;y<sliceHi;y+=TILE){
                            float lo=Math.max(sliceLo,y),hi=Math.min(sliceHi,y+TILE);
                            if(hi-lo<.0001f)continue;
                            float vb=V1-(V1-V0)*(lo-y)/TILE,vt=V1-(V1-V0)*(hi-y)/TILE;
                            icon.addVertex(m,e.x()+a*dx,lo,e.z()+a*dz).setUv(ul,vb).setColor(255,255,255,opacity);
                            icon.addVertex(m,e.x()+b*dx,lo,e.z()+b*dz).setUv(ur,vb).setColor(255,255,255,opacity);
                            icon.addVertex(m,e.x()+b*dx,hi,e.z()+b*dz).setUv(ur,vt).setColor(255,255,255,opacity);
                            icon.addVertex(m,e.x()+a*dx,hi,e.z()+a*dz).setUv(ul,vt).setColor(255,255,255,opacity);
                        }
                    }
                }
            }
            var pixels=icon.build();
            if(pixels!=null)com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(pixels);
            if(!logged&&pixels!=null){
                logged=true;
                com.mojang.logging.LogUtils.getLogger().info("GODONE_EMERALD_SHIELD_DRAW edges={} texture={} repeat_blocks=4 horizontal_ms=6400 vertical_ms=7800 camera_far_depth={} no_height_cap=true",edges.size(),EMERALD_PATTERN,depth);
            }
        } finally {
            com.mojang.blaze3d.systems.RenderSystem.enableCull();
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
            com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
            com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1,1,1,1);
            com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
        }
    }
}
