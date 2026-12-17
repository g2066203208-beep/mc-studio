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
    private record Edge(double x1,double z1,double x2,double z2,int negativeRgb,int positiveRgb,double floorY,double ceilingY,ResourceLocation material) {
        Edge(double x1,double z1,double x2,double z2,int negativeRgb,int positiveRgb,double floorY) {
            this(x1,z1,x2,z2,negativeRgb,positiveRgb,floorY,Double.NaN,null);
        }
        int visibleColor(Vec3 eye) {
            boolean negative = x1 == x2 ? eye.x < x1 : eye.z < z1;
            return negative ? negativeRgb : positiveRgb;
        }
    }
    private static ClientLevel world;
    private static List<Edge> edges = List.of();
    private static boolean firstDraw;
    private static ClientLevel reportedRealmWorld;
    private static final java.util.Set<String> tourRendered= new java.util.HashSet<>();
    private static boolean tour(){return Boolean.getBoolean("godone.qa.factionTour");}
    public static boolean tourDrew(String realm){return tourRendered.contains(realm);}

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
        var audit=tour()?new java.util.IdentityHashMap<Edge,String>():null;
        if(drawCities)visible.addAll(edges);
        var eyePos=event.getCamera().getPosition();
        for(var c:realms){
            var sprite=TerritoryNativeItems.sprite(c.banner());
            boolean capped=dev.realwalkers.territory.CapitalWard.villageCapital(mc.getSingleplayerServer(),c);
            var volume=capped?dev.realwalkers.territory.CapitalWard.visible(mc.getSingleplayerServer()):null;
            // A missing protection volume does not erase independently recorded territorial ownership.
            double lower=volume!=null?volume.bottom():Double.NaN;
            double upper=volume!=null?volume.top():Double.NaN;
            int ax=c.minX()*16,az=c.minZ()*16,bx=(c.maxX()+1)*16,bz=(c.maxZ()+1)*16;
            if(eyePos.x<ax-64||eyePos.x>bx+64||eyePos.z<az-64||eyePos.z>bz+64)continue;
            // Use the same claimed chunk mask as membership and the atlas.
            // Do not draw a bounding rectangle over water, recesses or unclaimed land.
            int first=visible.size();
            int lowX=Math.max(c.minX(),Mth.floor((eyePos.x-PREVIEW_RANGE)/16)-1);
            int highX=Math.min(c.maxX(),Mth.floor((eyePos.x+PREVIEW_RANGE)/16)+1);
            int lowZ=Math.max(c.minZ(),Mth.floor((eyePos.z-PREVIEW_RANGE)/16)-1);
            int highZ=Math.min(c.maxZ(),Mth.floor((eyePos.z+PREVIEW_RANGE)/16)+1);
            for(int cx=lowX;cx<=highX;cx++)for(int cz=lowZ;cz<=highZ;cz++){
                if(!c.owns(cx,cz))continue;
                int x=cx*16,z=cz*16,color=sprite==null?c.rgb():0xffffff;
                if(!c.owns(cx,cz-1))visible.add(new Edge(x,z,x+16,z,color,color,lower,upper,sprite));
                if(!c.owns(cx,cz+1))visible.add(new Edge(x,z+16,x+16,z+16,color,color,lower,upper,sprite));
                if(!c.owns(cx-1,cz))visible.add(new Edge(x,z,x,z+16,color,color,lower,upper,sprite));
                if(!c.owns(cx+1,cz))visible.add(new Edge(x+16,z,x+16,z+16,color,color,lower,upper,sprite));
            }
            if(audit!=null)for(int i=first;i<visible.size();i++)audit.put(visible.get(i),c.id());
        }
        for(var wall:prayerWalls) {
            var e=wall.edge();
            visible.add(new Edge(e.x0(),e.z0(),e.x1(),e.z1(),wall.rgb(),wall.rgb(),wall.floorY(),wall.floorY()+1,wall.material()));
        }
        var eye = event.getCamera().getPosition();
        double range = Math.min(PREVIEW_RANGE, mc.options.getEffectiveRenderDistance() * 16.0);
        double rangeSquared = range * range;
        double far = mc.gameRenderer.getDepthFar();
        float scroll = (Util.getMillis() % 3000L) / 3000.0f;
        float vTop = (float)Mth.frac(-(eye.y + far) * 0.5);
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
                    if (pale && !nativeItem) drawBatch(batch,eye,(float)far,scroll+1f/16f,vTop,0x3C4A5E,alpha*.72f);
                    drawBatch(batch,eye,(float)far,scroll,vTop,rgb,nativeItem?Math.min(.98f,alpha):alpha);
                    drawn += batch.size();
                    if(audit!=null)for(var face:batch){
                        var owner=audit.get(face);
                        if(owner!=null&&tourRendered.add(owner))
                            LogUtils.getLogger().info("GODONE_FACTION_TOUR_DRAW realm={} material={}",owner,color.getKey().texture());
                    }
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
        if(drawn>0&&!realms.isEmpty()&&reportedRealmWorld!=mc.level){
            reportedRealmWorld=mc.level;
            LogUtils.getLogger().info("GODONE_LIVE_FACTION_BORDER rendered {} nearby edges from territory ownership",drawn);
        }
        if (drawn > 0 && firstDraw && drawCities) {
            firstDraw = false;
            LogUtils.getLogger().info("JJ_FORCEFIELD native grid pass drew {} territory edges",drawn);
        }
    }

    private static void drawBatch(List<Edge> edges,Vec3 eye,float far,float scroll,float vTop,int rgb,float alpha) {
        RenderSystem.setShaderColor((rgb >> 16 & 255) / 255f,(rgb >> 8 & 255) / 255f,(rgb & 255) / 255f,alpha);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
        for (Edge edge : edges) append(buffer,edge,eye,far,scroll,vTop);
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    private static double distanceSquared(Edge e, Vec3 eye) {
        double dx = eye.x - Mth.clamp(eye.x,Math.min(e.x1,e.x2),Math.max(e.x1,e.x2));
        double dz = eye.z - Mth.clamp(eye.z,Math.min(e.z1,e.z2),Math.max(e.z1,e.z2));
        return dx*dx + dz*dz;
    }

    private static void append(BufferBuilder buffer,Edge e,Vec3 eye,float far,float scroll,float vTop) {
        // Each chunk edge advances eight texture repetitions at native density.
        // Chunk multiples are even, so adjoining straight spans meet without a UV seam.
        float x1=(float)(e.x1-eye.x), z1=(float)(e.z1-eye.z);
        float x2=(float)(e.x2-eye.x), z2=(float)(e.z2-eye.z);
        if(e.material()!=null){
            boolean bounded=Double.isFinite(e.floorY());
            boolean camp=bounded&&e.ceilingY()-e.floorY()<=1.01;
            // As with the vanilla world border: a stationary wall mesh carries
            // the moving texture. World coordinates keep neighboring spans in phase.
            float scale=camp?1f:.25f;
            double along0=e.x1==e.x2?e.z1:e.x1, along1=e.x1==e.x2?e.z2:e.x2;
            float u0=(float)Mth.frac(along0*scale)+scroll;
            float u1=u0+(float)(along1-along0)*scale;
            float lo=bounded?(float)(e.floorY()-eye.y):-far;
            float hi=bounded?(float)(e.ceilingY()-eye.y):far;
            double upperY=bounded?e.ceilingY():eye.y+far;
            float v0=(float)Mth.frac(-upperY*scale);
            float v1=v0+(hi-lo)*scale;
            buffer.addVertex(x1,lo,z1).setUv(u0,v1);
            buffer.addVertex(x2,lo,z2).setUv(u1,v1);
            buffer.addVertex(x2,hi,z2).setUv(u1,v0);
            buffer.addVertex(x1,hi,z1).setUv(u0,v0);
            return;
        }
        float u2=scroll + (float)(e.x2-e.x1+e.z2-e.z1)*0.5f;
        boolean temporary=Double.isFinite(e.floorY);
        float lower=temporary?(float)(e.floorY-eye.y):-far;
        float upper=temporary?lower+1:far;
        float top=temporary?(float)Mth.frac(-(e.floorY()+1)*.5):vTop;
        float vBottom=top+(temporary?.5f:far);
        buffer.addVertex(x1,lower,z1).setUv(scroll,vBottom);
        buffer.addVertex(x2,lower,z2).setUv(u2,vBottom);
        buffer.addVertex(x2,upper,z2).setUv(u2,top);
        buffer.addVertex(x1,upper,z1).setUv(scroll,top);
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
