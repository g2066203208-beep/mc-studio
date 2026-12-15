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
        /** One restrained 6-block emblem on each 16-block edge; no full-height wallpaper. */
        private static void drawEmeraldBorder(com.mojang.blaze3d.vertex.PoseStack stack,
             net.minecraft.world.phys.Vec3 eye,java.util.List<CityBoundaryState.EmblemEdge> edges){
            if(edges.isEmpty())return;
            var mc=net.minecraft.client.Minecraft.getInstance();
            double range=Math.min(176,mc.options.getEffectiveRenderDistance()*16.0);
            var m=stack.last().pose();
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
            com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
            com.mojang.blaze3d.systems.RenderSystem.depthMask(false);
            com.mojang.blaze3d.systems.RenderSystem.disableCull();
            try {
                final var tess=com.mojang.blaze3d.vertex.Tesselator.getInstance();
                final var quad=com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS;
                com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
                var band=tess.begin(quad,com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
                int visible=0;
                for(var edge:edges){
                    var e=edge.segment();
                    if(distance(e,eye.x,eye.z)>range)continue;
                    float y=edge.elevation()+3.25f;
                    int alpha=65;
                    band.addVertex(m,e.x(),y,e.z()).setColor(25,97,74,alpha);
                    band.addVertex(m,e.x2(),y,e.z2()).setColor(25,97,74,alpha);
                    band.addVertex(m,e.x2(),y+.23f,e.z2()).setColor(25,97,74,alpha);
                    band.addVertex(m,e.x(),y+.23f,e.z()).setColor(25,97,74,alpha);
                    visible++;
                }
                var lines=band.build();
                if(lines!=null)com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(lines);
                com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0,EMERALD_PATTERN);
                com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexShader);
                com.mojang.blaze3d.systems.RenderSystem.setShaderColor(.88f,.92f,.88f,.78f);
                var icon=tess.begin(quad,com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX);
                float phase=(float)(net.minecraft.Util.getMillis()%9000L)/9000f;
                float drift=.52f*(float)Math.sin(2*Math.PI*phase);
                for(var edge:edges){
                    var e=edge.segment();
                    if(distance(e,eye.x,eye.z)>range)continue;
                    float dx=(e.x2()-e.x())/16f,dz=(e.z2()-e.z())/16f;
                    float a=5f+drift,b=11f+drift;
                    float bottom=edge.elevation()+3.15f,top=bottom+6f;
                    icon.addVertex(m,e.x()+a*dx,bottom,e.z()+a*dz).setUv(0,1);
                    icon.addVertex(m,e.x()+b*dx,bottom,e.z()+b*dz).setUv(1,1);
                    icon.addVertex(m,e.x()+b*dx,top,e.z()+b*dz).setUv(1,0);
                    icon.addVertex(m,e.x()+a*dx,top,e.z()+a*dz).setUv(0,0);
                }
                var mesh=icon.build();
                if(mesh!=null){
                    com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(mesh);
                    if(!logged){
                        logged=true;
                        com.mojang.logging.LogUtils.getLogger().info("GODONE_CALM_EMERALD_BORDER_DRAW edges={} texture={} emblems_per_chunk_edge=1",visible,EMERALD_PATTERN);
                    }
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
