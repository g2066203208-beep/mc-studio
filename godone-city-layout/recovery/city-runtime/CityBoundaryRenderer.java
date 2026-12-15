package dev.realwalkers.city;

import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** NeoForge client feature; uses Minecraft’s own active forcefield resource, never bundled. */
public final class CityBoundaryRenderer {
    private CityBoundaryRenderer(){}
    public static void register(){
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(CityBoundaryRenderer::render);
    }
    private static void render(RenderLevelStageEvent event){
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL || CityBoundaryState.snapshot().foundingCity().isEmpty())return;
        var eye=event.getCamera().getPosition();
        var stack=new com.mojang.blaze3d.vertex.PoseStack();
        stack.mulPose(event.getModelViewMatrix());
        stack.translate(-eye.x,-eye.y,-eye.z);
        var surfaces=CityBoundaryState.snapshot();
        drawEmeraldBorder(stack,eye,surfaces.foundingCity());
    }
        private static final net.minecraft.resources.ResourceLocation EMERALD_PATTERN=
            net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/item/emerald.png");
        private static boolean logged=false;
        private static double distance(CityChunkBoundary.Segment e, double x, double z) {
            double dx=x-net.minecraft.util.Mth.clamp(x,e.x(),e.x2());
            double dz=z-net.minecraft.util.Mth.clamp(z,e.z(),e.z2());
            return Math.hypot(dx,dz);
        }
    // Same two-block cadence as the native world border: eight columns per chunk side.
    private static final float TILE=2f;
    private static final float U0=2f/16f, U1=14f/16f, V0=1f/16f, V1=15f/16f;
    private static void drawEmeraldBorder(com.mojang.blaze3d.vertex.PoseStack stack,
         net.minecraft.world.phys.Vec3 eye,java.util.List<CityBoundaryState.EmblemEdge> all){
        var mc=net.minecraft.client.Minecraft.getInstance();
        double range=Math.min(176,mc.options.getEffectiveRenderDistance()*16.0);
        var edges=all.stream().filter(e->distance(e.segment(),eye.x,eye.z)<range).toList();
        if(edges.isEmpty())return;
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
                var e=edge.segment();float floor=edge.floor(),top=floor+edge.height();
                pane.addVertex(m,e.x(),floor,e.z()).setColor(21,112,77,58);
                pane.addVertex(m,e.x2(),floor,e.z2()).setColor(21,112,77,58);
                pane.addVertex(m,e.x2(),top,e.z2()).setColor(21,112,77,13);
                pane.addVertex(m,e.x(),top,e.z()).setColor(21,112,77,13);
            }
            com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(pane.buildOrThrow());
            com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0,EMERALD_PATTERN);
            com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexShader);
            com.mojang.blaze3d.systems.RenderSystem.setShaderColor(.78f,.89f,.82f,.52f);
            var icon=tess.begin(quad,com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX);
            long ms=net.minecraft.Util.getMillis();
            float horizontal=TILE*(ms%3200L)/3200f,vertical=TILE*(ms%3900L)/3900f;
            for(var edge:edges){
                var e=edge.segment();float dx=(e.x2()-e.x())/16f,dz=(e.z2()-e.z())/16f;
                float shift=e.uvSign()>0?horizontal:(TILE-horizontal)%TILE;
                // Clip each moving tile at the parcel's edges. Tight UVs remove only the native
                // empty gutter; eight motif columns stay in the same 16-block spacing.
                for(float x=shift-TILE;x<16;x+=TILE){
                    float a=Math.max(0,x),b=Math.min(16,x+TILE);
                    if(b-a<.0001f)continue;
                    float ul=U0+(U1-U0)*(a-x)/TILE,ur=U0+(U1-U0)*(b-x)/TILE;
                    for(float y=vertical-TILE;y<edge.height();y+=TILE){
                        float lo=Math.max(0,y),hi=Math.min(edge.height(),y+TILE);
                        if(hi-lo<.0001f)continue;
                        float vb=V1-(V1-V0)*(lo-y)/TILE,vt=V1-(V1-V0)*(hi-y)/TILE;
                        icon.addVertex(m,e.x()+a*dx,edge.floor()+lo,e.z()+a*dz).setUv(ul,vb);
                        icon.addVertex(m,e.x()+b*dx,edge.floor()+lo,e.z()+b*dz).setUv(ur,vb);
                        icon.addVertex(m,e.x()+b*dx,edge.floor()+hi,e.z()+b*dz).setUv(ur,vt);
                        icon.addVertex(m,e.x()+a*dx,edge.floor()+hi,e.z()+a*dz).setUv(ul,vt);
                    }
                }
            }
            com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(icon.buildOrThrow());
            if(!logged){
                logged=true;
                com.mojang.logging.LogUtils.getLogger().info("GODONE_EMERALD_SHIELD_DRAW edges={} texture={} repeat_blocks=2 horizontal_ms=3200 vertical_ms=3900",edges.size(),EMERALD_PATTERN);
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
