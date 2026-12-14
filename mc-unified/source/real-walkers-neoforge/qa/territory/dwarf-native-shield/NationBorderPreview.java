package dev.aeroprobe;

import com.mojang.blaze3d.platform.GlStateManager;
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

/** QA territory forcefields. Their face patterns do not change the real world border. */
@EventBusSubscriber(modid="aeroprobe", value = Dist.CLIENT)
public final class NationBorderPreview {
    private static final String FILE = System.getProperty("realwalkers.qaNationBoundaryFile");
    private static final boolean DWARF_WITNESS=Boolean.getBoolean("godone.dwarfBorderWitness");
    private static final ResourceLocation GRID = ResourceLocation.withDefaultNamespace("textures/misc/forcefield.png");
    private static final int LIMIT = 16_384, OPACITY_BUCKETS = 8;
    private static final double PREVIEW_RANGE = 64.0;
    // The native asset peaks at 171/255 alpha. A 1.4 multiplier makes
    // the central stripe strongly colored without filling transparent gaps.
    private static final float PEAK_OPACITY = 1.40f;
    private static final java.util.Set<String> STRIPES = java.util.Set.of(
        "vertical","diagonal","reverse","horizontal","chevron","double","ladder","diamond",
        "zigzag","pinstripe","sash","wave","tiles","bracket","herringbone","broken",
        "faction_heaven","faction_ocean","faction_industry","faction_arcane","faction_town","faction_village_emerald",
        "faction_mercenary","faction_raider","faction_dragon","faction_swarm","faction_undead",
        "faction_anomaly","faction_wild","faction_nether","faction_end","faction_deep","faction_ink");
    private record Face(int rgb,ResourceLocation texture) {}
    private record Edge(int x1,int z1,int x2,int z2,Face negativeFace,Face positiveFace) {
        Face visibleFace(Vec3 eye) {
            boolean negative = x1 == x2 ? eye.x < x1 : eye.z < z1;
            return negative ? negativeFace : positiveFace;
        }
    }
    private static ClientLevel world;
    private static List<Edge> edges = List.of();
    private static boolean firstDraw;
    private static boolean qichengTerritory;
    private static Path activeFile;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        if (server == null || mc.level == null || !mc.level.dimension().equals(Level.OVERWORLD)) {
            world = null; activeFile=null; qichengTerritory=false; edges=List.of(); return;
        }
        String levelName=server.getWorldData().getLevelName();
        boolean exhibit=Boolean.getBoolean("realwalkers.qaFactionExhibition");
        boolean mechanical="Qicheng".equals(levelName)&&server.overworld().getSeed()==162601&&!exhibit;
        Path path=mechanical?server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
             .resolve("data").resolve("mechanical-territory.edges"):FILE!=null&&
                 ("JJ Nations QA".equals(levelName)||("Qicheng".equals(levelName)&&exhibit))?Path.of(FILE):null;
        if(path==null || (!mechanical&&!Files.isRegularFile(path))){
            world=null;activeFile=null;qichengTerritory=false;edges=List.of();return;
        }
        if(world==mc.level&&path.equals(activeFile))return;
        world=mc.level;activeFile=path;qichengTerritory=mechanical;firstDraw=true;
        if(mechanical){
            var villagePath=path.resolveSibling("village-territory.edges");
            var machine=Files.isRegularFile(path)?read(path):List.<Edge>of();
            var village=Files.isRegularFile(villagePath)?read(villagePath):List.<Edge>of();
            var both=new ArrayList<Edge>(machine.size()+village.size());
            both.addAll(machine);
            both.addAll(village);
            var dwarfPath=path.resolveSibling("dwarf-territory.edges");
            if(!Files.isRegularFile(dwarfPath)&&DWARF_WITNESS)dwarfPath=path.resolveSibling("dwarf-visual-witness.edges");
            var dwarf=Files.isRegularFile(dwarfPath)?read(dwarfPath):List.<Edge>of();
            both.addAll(dwarf);
            edges=List.copyOf(both);
            LogUtils.getLogger().info("JJ_FORCEFIELD combined full-height outer edges: mechanical={} village={} dwarf={}",machine.size(),village.size(),dwarf.size());
        }else{
            edges=read(path);
            LogUtils.getLogger().info("JJ_FORCEFIELD loaded {} faction exterior edges",edges.size());
        }
    }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent event) {
        // This hook is dispatched immediately before the real world-border pass,
        // still in the world camera transform, including the vanilla weather target.
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || edges.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level != world) return;
        var eye = event.getCamera().getPosition();
        double range = qichengTerritory ? 768.0 : Math.min(PREVIEW_RANGE, mc.options.getEffectiveRenderDistance() * 16.0);
        double rangeSquared = range * range;
        double far = mc.gameRenderer.getDepthFar();
        boolean exhibition=Boolean.getBoolean("realwalkers.qaFactionExhibition");
        float scroll = exhibition ? 0f : (Util.getMillis() % 12000L) / 12000.0f;
        float vTop = scroll - (float)Mth.frac(eye.y * 0.125);
        int drawn = 0;
        var colors = new LinkedHashMap<Face,Map<Integer,List<Edge>>>();
        for (Edge edge : edges) {
            double distance = distanceSquared(edge,eye);
            if (distance >= rangeSquared) continue;
            double fraction = 1.0 - Math.sqrt(distance) / range;
            int level = (int)Math.round(OPACITY_BUCKETS * fraction * fraction);
            if (level == 0) continue;
            colors.computeIfAbsent(edge.visibleFace(eye), ignored -> new LinkedHashMap<>())
                .computeIfAbsent(level, ignored -> new ArrayList<>()).add(edge);
        }
        for (var color : colors.entrySet()) {
            if(color.getKey().texture().equals(NativeTerritoryIcons.ANVIL)&&!NativeTerritoryIcons.anvilReady(mc))continue;
            int rgb = color.getKey().rgb();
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
                    boolean heraldry = color.getKey().texture().getPath().contains("/faction_");
                    if (NativeTerritoryIcons.isNative(color.getKey().texture())) {
                        alpha=Boolean.getBoolean("realwalkers.mechanicalLowOrbit")
                            ? Math.min(.73f,Math.max(.34f,alpha*.63f)):Math.min(.98f,Math.max(.46f,alpha));
                    } else if (heraldry) {
                        if(exhibition)alpha=Math.max(.93f,alpha); else if(qichengTerritory)alpha=Boolean.getBoolean("realwalkers.mechanicalLowOrbit")
                          ? Math.min(.55f,Math.max(.17f,alpha*.44f)):Math.max(.42f,alpha);
                        int luminance=(54*(rgb>>16&255)+183*(rgb>>8&255)+19*(rgb&255))/256;
                        int keyline=luminance<80?0xAFC3D7:0x26323D;
                        // One pixel on either side gives the actual emblem a readable outline,
                        // rather than washing its faction hue toward the sky color.
                        drawBatch(batch,eye,(float)far,scroll+1f/64,vTop,keyline,alpha*.74f);
                        drawBatch(batch,eye,(float)far,scroll-1f/64,vTop,keyline,alpha*.74f);
                    } else {
                        boolean pale=(rgb>>16&255)>208&&(rgb>>8&255)>208&&(rgb&255)>208;
                        if(pale)drawBatch(batch,eye,(float)far,scroll+1f/16f,vTop,0x3C4A5E,alpha*.72f);
                    }
                    drawBatch(batch,eye,(float)far,scroll,vTop,rgb,alpha);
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
        if (drawn > 0 && firstDraw) {
            firstDraw = false;
            LogUtils.getLogger().info("JJ_FORCEFIELD faction pattern pass drew {} territory edges",drawn);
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
        // One full-width emblem tile per chunk segment.
        float x1=(float)(e.x1-eye.x), z1=(float)(e.z1-eye.z);
        float x2=(float)(e.x2-eye.x), z2=(float)(e.z2-eye.z);
        float u2=scroll + (e.x2-e.x1+e.z2-e.z1)*0.0625f;
        if (Boolean.getBoolean("realwalkers.qaFactionExhibition")) {
            float bottom=(float)(94-eye.y), top=(float)(110-eye.y);
            buffer.addVertex(x1,bottom,z1).setUv(scroll,1.0f);
            buffer.addVertex(x2,bottom,z2).setUv(u2,1.0f);
            buffer.addVertex(x2,top,z2).setUv(u2,0.0f);
            buffer.addVertex(x1,top,z1).setUv(scroll,0.0f);
            return;
        }
        if(qichengTerritory){
            // Match a native border's continuous vertical plane: extend past
            // both ends of the visible world frustum, even if the camera flies.
            // Anchor the original 16-block gear tile at world Y=151, without
            // stretching it or making the pattern swim as the camera moves.
            float span=Math.max(16f,far);
            float phase=(float)Mth.frac((151.0-eye.y)/16.0);
            float bottomV=phase+span/16f, topV=phase-span/16f;
            buffer.addVertex(x1,-span,z1).setUv(scroll,bottomV);
            buffer.addVertex(x2,-span,z2).setUv(u2,bottomV);
            buffer.addVertex(x2,span,z2).setUv(u2,topV);
            buffer.addVertex(x1,span,z1).setUv(scroll,topV);
            return;
        }
        float vBottom=vTop+far*0.25f;
        buffer.addVertex(x1,-far,z1).setUv(scroll,vBottom);
        buffer.addVertex(x2,-far,z2).setUv(u2,vBottom);
        buffer.addVertex(x2,far,z2).setUv(u2,vTop);
        buffer.addVertex(x1,far,z1).setUv(scroll,vTop);
    }

    private static Face face(int rgb,String stripe) {
        if(qichengTerritory){
            if(stripe.equals("faction_dwarf_anvil"))return new Face(0xffffff,NativeTerritoryIcons.ANVIL);
            if(stripe.equals("faction_village_emerald"))return new Face(0xffffff,NativeTerritoryIcons.EMERALD);
            if(stripe.equals("faction_industry")&&NativeTerritoryIcons.gearReady(Minecraft.getInstance()))
                return new Face(0xffffff,NativeTerritoryIcons.CREATE_GEAR);
        }
        if (stripe.equals("vanilla")) return new Face(rgb, GRID);
        if (!STRIPES.contains(stripe)) throw new IllegalArgumentException("Unknown territory stripe: "+stripe);
        return new Face(rgb, ResourceLocation.fromNamespaceAndPath("realwalkers","textures/boundary/"+stripe+".png"));
    }

    private static List<Edge> read(Path file) {
        var result = new ArrayList<Edge>();
        try {
            if (Files.size(file)>1_048_576) return List.of();
            for (String line : Files.readAllLines(file)) {
                if (line.isBlank()) continue;
                var t = line.strip().split("\\s+");
                if ((t.length!=5 && t.length!=6 && t.length!=8) || result.size()==LIMIT) return List.of();
                int neg = Integer.parseUnsignedInt(t[4],16);
                int pos = Integer.parseUnsignedInt(t[t.length==5?4:5],16);
                var e = new Edge(Integer.parseInt(t[0]),Integer.parseInt(t[1]),
                    Integer.parseInt(t[2]),Integer.parseInt(t[3]),
                    face(neg,t.length==8?t[6]:"vanilla"),face(pos,t.length==8?t[7]:"vanilla"));
                if (Math.abs((long)e.x2-e.x1)+Math.abs((long)e.z2-e.z1)!=16 ||
                    e.x1%16!=0 || e.z1%16!=0 || e.x2%16!=0 || e.z2%16!=0 ||
                    ((neg | pos) & 0xff000000)!=0) return List.of();
                result.add(e);
            }
        } catch (Exception e) {
            LogUtils.getLogger().warn("JJ_BORDER_PREVIEW could not read QA boundary: {}", e.toString());
            return List.of();
        }
        return List.copyOf(result);
    }
}
