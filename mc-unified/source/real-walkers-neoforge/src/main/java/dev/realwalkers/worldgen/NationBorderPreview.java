package dev.realwalkers.worldgen;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Read-only QA outlines, drawn over real terrain without placing any block or entity. */
@EventBusSubscriber(modid = "realwalkers", value = Dist.CLIENT)
public final class NationBorderPreview {
    private static final String FILE = System.getProperty("realwalkers.qaNationBoundaryFile");
    private static final int LIMIT = 512, STEP = 4;
    private record Edge(int x1,int z1,int x2,int z2,int rgb) {}
    private record Segment(double x1,double y1,double z1,double x2,double y2,double z2,int rgb) {}
    private static ClientLevel world;
    private static List<Edge> edges = List.of();
    private static List<Segment> segments = List.of();

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (FILE == null) return;
        var mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        if (server == null || !"JJ Nations QA".equals(server.getWorldData().getLevelName()) ||
                mc.level == null || !mc.level.dimension().equals(Level.OVERWORLD)) {
            world = null; edges = List.of(); segments = List.of(); return;
        }
        if (world != mc.level) {
            world = mc.level;
            edges = read(Path.of(FILE));
            LogUtils.getLogger().info("JJ_BORDER_PREVIEW loaded {} terrain edges; no world edits", edges.size());
        }
        if (world.getGameTime() % 20 != 0 && !segments.isEmpty()) return;
        var next = new ArrayList<Segment>();
        for (var e : edges) {
            int dx = Integer.signum(e.x2 - e.x1), dz = Integer.signum(e.z2 - e.z1);
            for (int t = 0; t < 16; t += STEP) {
                int x1 = e.x1 + t*dx, z1 = e.z1 + t*dz;
                int x2 = x1 + STEP*dx, z2 = z1 + STEP*dz;
                if (!world.hasChunkAt(new BlockPos(x1,0,z1)) || !world.hasChunkAt(new BlockPos(x2,0,z2))) continue;
                double y1 = surface(x1,z1), y2 = surface(x2,z2);
                if (Math.abs(y1-y2)>12) continue; // avoid a false bridge across a cliff
                next.add(new Segment(x1,y1,z1,x2,y2,z2,e.rgb));
            }
        }
        segments = List.copyOf(next);
    }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent event) {
        if (FILE == null || event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || segments.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level != world) return;
        var eye = event.getCamera().getPosition();
        var pose = new PoseStack();
        pose.translate(-eye.x,-eye.y,-eye.z);
        var type = RenderType.debugQuads();
        var source = mc.renderBuffers().bufferSource();
        var vertices = source.getBuffer(type);
        for (Segment s : segments) {
            float x = s.x1 == s.x2 ? .75f : 0f, z = s.z1 == s.z2 ? .75f : 0f;
            int r = s.rgb >> 16, g = s.rgb >> 8 & 255, b = s.rgb & 255;
            vertices.addVertex(pose.last(),(float)s.x1-x,(float)s.y1,(float)s.z1-z).setColor(r,g,b,230);
            vertices.addVertex(pose.last(),(float)s.x2-x,(float)s.y2,(float)s.z2-z).setColor(r,g,b,230);
            vertices.addVertex(pose.last(),(float)s.x2+x,(float)s.y2,(float)s.z2+z).setColor(r,g,b,230);
            vertices.addVertex(pose.last(),(float)s.x1+x,(float)s.y1,(float)s.z1+z).setColor(r,g,b,230);
        }
        source.endBatch(type);
    }

    private static double surface(int x,int z) {
        return world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)+.45;
    }

    private static List<Edge> read(Path file) {
        var result = new ArrayList<Edge>();
        try {
            if (Files.size(file)>48_000) return List.of();
            for (String line : Files.readAllLines(file)) {
                if (line.isBlank()) continue;
                var t = line.strip().split("\\s+");
                if (t.length!=5 || result.size()==LIMIT) return List.of();
                var e = new Edge(Integer.parseInt(t[0]),Integer.parseInt(t[1]),
                    Integer.parseInt(t[2]),Integer.parseInt(t[3]),Integer.parseUnsignedInt(t[4],16));
                if (Math.abs((long)e.x2-e.x1)+Math.abs((long)e.z2-e.z1)!=16 ||
                    e.x1%16!=0 || e.z1%16!=0 || e.x2%16!=0 || e.z2%16!=0 ||
                    (e.rgb & 0xff000000)!=0) return List.of();
                result.add(e);
            }
        } catch (Exception e) {
            LogUtils.getLogger().warn("JJ_BORDER_PREVIEW could not read QA boundary: {}", e.toString());
            return List.of();
        }
        return List.copyOf(result);
    }
}
