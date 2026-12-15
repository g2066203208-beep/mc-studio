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
        private static void drawEmeraldBorder(com.mojang.blaze3d.vertex.PoseStack stack,net.minecraft.world.phys.Vec3 eye,java.util.List<CityChunkBoundary.Segment> edges){
            if(edges.isEmpty())return;
            var mc=net.minecraft.client.Minecraft.getInstance();
            double range=mc.options.getEffectiveRenderDistance()*16.0;
            double near=edges.stream().mapToDouble(a->distance(a,eye.x,eye.z)).min().orElse(range);
            if(near>=range)return;
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            com.mojang.blaze3d.systems.RenderSystem.enableDepthTest();
            com.mojang.blaze3d.systems.RenderSystem.blendFuncSeparate(
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE,
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ZERO);
            com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0,EMERALD_PATTERN);
            com.mojang.blaze3d.systems.RenderSystem.depthMask(net.minecraft.client.Minecraft.useShaderTransparency());
            // Untinted: actual green, transparency and pixel edges come from the native item art.
            com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1f,1f,1f,(float)Math.pow(1-near/range,4));
            com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexShader);
            com.mojang.blaze3d.systems.RenderSystem.polygonOffset(-3,-3);
            com.mojang.blaze3d.systems.RenderSystem.enablePolygonOffset();
            com.mojang.blaze3d.systems.RenderSystem.disableCull();
            try {
                float d=mc.gameRenderer.getDepthFar();
                float drift=(net.minecraft.Util.getMillis()%3000L)/3000f;
                float topUV=drift-(float)net.minecraft.util.Mth.frac(eye.y*.5);
                float botUV=topUV+d;
                var builder=com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(
                    com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX);
                var matrix=stack.last().pose();
                int visible=0;
                for(var e:edges){
                    if(distance(e,eye.x,eye.z)>range)continue;
                    float u=drift+((e.x()!=e.x2()?e.x():e.z())&1)*.5f*e.uvSign();
                    float u2=u+8f*e.uvSign(); // vanilla one repeat per two blocks, eight per 16-block edge
                    float bottom=(float)eye.y-d,top=(float)eye.y+d;
                    builder.addVertex(matrix,e.x(),bottom,e.z()).setUv(u,botUV);
                    builder.addVertex(matrix,e.x2(),bottom,e.z2()).setUv(u2,botUV);
                    builder.addVertex(matrix,e.x2(),top,e.z2()).setUv(u2,topUV);
                    builder.addVertex(matrix,e.x(),top,e.z()).setUv(u,topUV);
                    visible++;
                }
                var mesh=builder.build();
                if(mesh!=null){
                    com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(mesh);
                    if(!logged){
                        logged=true;
                        com.mojang.logging.LogUtils.getLogger().info("GODONE_EMERALD_BORDER_DRAW edges={} texture={} vanilla_border_scale_and_scroll=true",visible,EMERALD_PATTERN);
                    }
                }
            } finally {
                com.mojang.blaze3d.systems.RenderSystem.enableCull();
                com.mojang.blaze3d.systems.RenderSystem.polygonOffset(0,0);
                com.mojang.blaze3d.systems.RenderSystem.disablePolygonOffset();
                com.mojang.blaze3d.systems.RenderSystem.disableBlend();
                com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
                com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1,1,1,1);
                com.mojang.blaze3d.systems.RenderSystem.depthMask(true);
            }
        }
}
