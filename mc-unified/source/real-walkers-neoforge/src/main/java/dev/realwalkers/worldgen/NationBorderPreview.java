package dev.realwalkers.worldgen;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.realwalkers.RoadPrayerWard;
import dev.realwalkers.territory.TerritoryHundredRuntime;
import dev.realwalkers.territory.TerritoryNativeItems;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Visual territory boundaries. Does not alter blocks or the actual world border. */
@EventBusSubscriber(modid = "realwalkers", value = Dist.CLIENT)
public final class NationBorderPreview {
    private static final String FILE = System.getProperty("realwalkers.qaNationBoundaryFile");
    private static final ResourceLocation GRID = ResourceLocation.withDefaultNamespace("textures/misc/forcefield.png");
    private static final int LIMIT = 16_384, OPACITY_BUCKETS = 8;
    private static final double PREVIEW_RANGE = 64.0;
    // The native asset peaks at 171/255 alpha. A 1.4 multiplier makes
    // the central stripe strongly colored without filling transparent gaps.
    private static final float PEAK_OPACITY = 1.40f;
    private record Face(int rgb,ResourceLocation texture) {}
    private record Edge(double x1,double z1,double x2,double z2,int negativeRgb,int positiveRgb,double floorY,ResourceLocation material) {
        Edge(double x1,double z1,double x2,double z2,int negativeRgb,int positiveRgb,double floorY) {
            this(x1,z1,x2,z2,negativeRgb,positiveRgb,floorY,null);
        }
        int visibleColor(Vec3 eye) {
            boolean negative = x1 == x2 ? eye.x < x1 : eye.z < z1;
            return negative ? negativeRgb : positiveRgb;
        }
    }
    private static ClientLevel world;
    private static List<Edge> edges = List.of();
    private static boolean firstDraw;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (FILE == null) return;
        var mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        if (server == null || !"JJ Nations QA".equals(server.getWorldData().getLevelName()) ||
                mc.level == null || !mc.level.dimension().equals(Level.OVERWORLD)) {
            world = null; edges = List.of(); return;
        }
        if (world == mc.level) return;
        world = mc.level;
        firstDraw = true;
        edges = read(Path.of(FILE));
        LogUtils.getLogger().info("JJ_FORCEFIELD loaded {} exterior edges without world edits",edges.size());
    }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent event) {
        // This hook is dispatched immediately before the real world-border pass,
        // still in the world camera transform, including the vanilla weather target.
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var prayerWalls=RoadPrayerWard.walls(mc.getSingleplayerServer(),mc.level.dimension().location());
        boolean drawCities=mc.level==world&&!edges.isEmpty();
        var realms=mc.level.dimension().equals(Level.OVERWORLD)
             ? TerritoryHundredRuntime.claims(mc.getSingleplayerServer()) : java.util.List.<dev.realwalkers.territory.TerritoryHundredPlan.Claim>of();
        if (!drawCities&&prayerWalls.isEmpty()&&realms.isEmpty())return;
        var visible=new ArrayList<Edge>();
        if(drawCities)visible.addAll(edges);
        var eyePos=event.getCamera().getPosition();
        for(var c:realms){
            var sprite=TerritoryNativeItems.sprite(c.banner());
            int ax=c.minX()*16,az=c.minZ()*16,bx=(c.maxX()+1)*16,bz=(c.maxZ()+1)*16;
            if(eyePos.x<ax-64||eyePos.x>bx+64||eyePos.z<az-64||eyePos.z>bz+64)continue;
            // Split at normal native 16-block texture joins, so the city grid repeats at the proper scale.
            for(int x=ax;x<bx;x+=16){
                visible.add(new Edge(x,az,x+16,az,0xffffff,0xffffff,Double.NaN,sprite));
                visible.add(new Edge(x,bz,x+16,bz,0xffffff,0xffffff,Double.NaN,sprite));
            }
            for(int z=az;z<bz;z+=16){
                visible.add(new Edge(ax,z,ax,z+16,0xffffff,0xffffff,Double.NaN,sprite));
                visible.add(new Edge(bx,z,bx,z+16,0xffffff,0xffffff,Double.NaN,sprite));
            }
        }
        for(var wall:prayerWalls) {
            var e=wall.edge();
            visible.add(new Edge(e.x0(),e.z0(),e.x1(),e.z1(),wall.rgb(),wall.rgb(),wall.floorY(),wall.material()));
        }
        var eye = event.getCamera().getPosition();
        double range = Math.min(PREVIEW_RANGE, mc.options.getEffectiveRenderDistance() * 16.0);
        double rangeSquared = range * range;
        double far = mc.gameRenderer.getDepthFar();
        float scroll = (Util.getMillis() % 3000L) / 3000.0f;
        float spin = (Util.getMillis() % 4200L) * (float)(2 * Math.PI / 4200.0);
        float vTop = scroll - (float)Mth.frac(eye.y * 0.5);
        int drawn = 0;
        var colors = new LinkedHashMap<Face,Map<Integer,List<Edge>>>();
        for (Edge edge : visible) {
            double distance = distanceSquared(edge,eye);
            if (distance >= rangeSquared) continue;
            double fraction = 1.0 - Math.sqrt(distance) / range;
            int level = (int)Math.round(OPACITY_BUCKETS * fraction * fraction);
            if (level == 0) continue;
            colors.computeIfAbsent(new Face(edge.visibleColor(eye),edge.material()==null?GRID:edge.material()), ignored -> new LinkedHashMap<>())
                .computeIfAbsent(level, ignored -> new ArrayList<>()).add(edge);
        }
        for (var color : colors.entrySet()) {
            int rgb = color.getKey().rgb();
            boolean nativeItem=!GRID.equals(color.getKey().texture());
            RenderSystem.enableBlend();
            RenderSystem.enableDepthTest();
            // Vanilla additive light approaches white over snow and clouds.
            // Alpha-composite the same native scrolling grid to preserve the dye hue.
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA,
                    GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            RenderSystem.setShaderTexture(0, color.getKey().texture());
            RenderSystem.depthMask(Minecraft.useShaderTransparency());
            RenderSystem.setShader(GameRenderer::getPositionTexShader);
            RenderSystem.polygonOffset(-3f,-3f);
            RenderSystem.enablePolygonOffset();
            RenderSystem.disableCull();
            try {
                // Attenuate each edge instead of using the nearest edge for all of them.
                // At concave turns that would add several bright grids over the same snow.
                for (int i = 1; i <= OPACITY_BUCKETS; i++) {
                    var batch = color.getValue().get(i);
                    if (batch == null) continue;
                    float alpha = i * PEAK_OPACITY / OPACITY_BUCKETS;
                    // A one-texel dark rim keeps the white faction distinct over snow.
                    boolean pale = (rgb >> 16 & 255) > 208 && (rgb >> 8 & 255) > 208 && (rgb & 255) > 208;
                    if (pale && !nativeItem) drawBatch(batch,eye,(float)far,scroll+1f/16f,vTop,spin,0x3C4A5E,alpha*.72f);
                    drawBatch(batch,eye,(float)far,scroll,vTop,spin,rgb,nativeItem?Math.min(.98f,alpha):alpha);
                    drawn += batch.size();
                }
            } finally {
                RenderSystem.enableCull();
                RenderSystem.polygonOffset(0f,0f);
                RenderSystem.disablePolygonOffset();
                RenderSystem.disableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1f,1f,1f,1f);
                RenderSystem.depthMask(Minecraft.useShaderTransparency());
            }
        }
        if (drawn > 0 && firstDraw && drawCities) {
            firstDraw = false;
            LogUtils.getLogger().info("JJ_FORCEFIELD native grid pass drew {} territory edges",drawn);
        }
    }

    private static void drawBatch(List<Edge> edges,Vec3 eye,float far,float scroll,float vTop,float spin,int rgb,float alpha) {
        RenderSystem.setShaderColor((rgb >> 16 & 255) / 255f,(rgb >> 8 & 255) / 255f,(rgb & 255) / 255f,alpha);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
        for (Edge edge : edges) append(buffer,edge,eye,far,scroll,vTop,spin);
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    private static double distanceSquared(Edge e, Vec3 eye) {
        double dx = eye.x - Mth.clamp(eye.x,Math.min(e.x1,e.x2),Math.max(e.x1,e.x2));
        double dz = eye.z - Mth.clamp(eye.z,Math.min(e.z1,e.z2),Math.max(e.z1,e.z2));
        return dx*dx + dz*dz;
    }

    private static void append(BufferBuilder buffer,Edge e,Vec3 eye,float far,float scroll,float vTop,float spin) {
        // Each chunk edge advances eight texture repetitions at native density.
        // Chunk multiples are even, so adjoining straight spans meet without a UV seam.
        float x1=(float)(e.x1-eye.x), z1=(float)(e.z1-eye.z);
        float x2=(float)(e.x2-eye.x), z2=(float)(e.z2-eye.z);
        if(e.material()!=null || Double.isFinite(e.floorY())){
            boolean camp=Double.isFinite(e.floorY());
            float along=Mth.sqrt((x2-x1)*(x2-x1)+(z2-z1)*(z2-z1));
            if(along<1e-5f)return;
            int columns=Math.max(1,Mth.ceil(along/(camp?1f:4f)));
            float width=Math.min(camp?.90f:3.65f,along/columns*.93f);
            float height=camp?.90f:3.65f;
            int first=camp?0:Mth.floor((eye.y-far)/4.0);
            int last=camp?0:Mth.ceil((eye.y+far)/4.0)-1;
            for(int i=0;i<columns;i++){
                float t=(i+.5f)/columns;
                float x=Mth.lerp(t,x1,x2), z=Mth.lerp(t,z1,z2);
                for(int row=first;row<=last;row++){
                    float y=(float)((camp?e.floorY()+.5:row*4.0+2.0)-eye.y);
                    // Fixed centers preserve the exact perimeter. Crossed planes prevent
                    // the rotating badge from vanishing when one plane turns edge-on.
                    float angle=spin+(float)((e.x1+(e.x2-e.x1)*t)*.032+(e.z1+(e.z2-e.z1)*t)*.024);
                    float dx=Mth.cos(angle)*width*.5f,dz=Mth.sin(angle)*width*.5f;
                    badge(buffer,x,y,z,dx,dz,height*.5f);
                    badge(buffer,x,y,z,-dz,dx,height*.5f);
                }
            }
            return;
        }
        float u2=scroll + (float)(e.x2-e.x1+e.z2-e.z1)*0.5f;
        boolean temporary=Double.isFinite(e.floorY);
        float lower=temporary?(float)(e.floorY-eye.y):-far;
        float upper=temporary?lower+1:far;
        float vBottom=vTop+(temporary?.5f:far);
        buffer.addVertex(x1,lower,z1).setUv(scroll,vBottom);
        buffer.addVertex(x2,lower,z2).setUv(u2,vBottom);
        buffer.addVertex(x2,upper,z2).setUv(u2,vTop);
        buffer.addVertex(x1,upper,z1).setUv(scroll,vTop);
    }

    private static void badge(BufferBuilder b,float x,float y,float z,float dx,float dz,float halfHeight){
        b.addVertex(x-dx,y-halfHeight,z-dz).setUv(0,1);
        b.addVertex(x+dx,y-halfHeight,z+dz).setUv(1,1);
        b.addVertex(x+dx,y+halfHeight,z+dz).setUv(1,0);
        b.addVertex(x-dx,y+halfHeight,z-dz).setUv(0,0);
    }

    private static List<Edge> read(Path file) {
        var result = new ArrayList<Edge>();
        try {
            if (Files.size(file)>1_048_576) return List.of();
            for (String line : Files.readAllLines(file)) {
                if (line.isBlank()) continue;
                var t = line.strip().split("\\s+");
                if ((t.length!=5 && t.length!=6) || result.size()==LIMIT) return List.of();
                var e = new Edge(Integer.parseInt(t[0]),Integer.parseInt(t[1]),
                    Integer.parseInt(t[2]),Integer.parseInt(t[3]),Integer.parseUnsignedInt(t[4],16),
                    Integer.parseUnsignedInt(t[t.length-1],16),Double.NaN);
                if (Math.abs((long)e.x2-e.x1)+Math.abs((long)e.z2-e.z1)!=16 ||
                    e.x1%16!=0 || e.z1%16!=0 || e.x2%16!=0 || e.z2%16!=0 ||
                    ((e.negativeRgb | e.positiveRgb) & 0xff000000)!=0) return List.of();
                result.add(e);
            }
        } catch (Exception e) {
            LogUtils.getLogger().warn("JJ_BORDER_PREVIEW could not read QA boundary: {}", e.toString());
            return List.of();
        }
        return List.copyOf(result);
    }
}
