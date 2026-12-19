package dev.realwalkers;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** Local single-player camera blocking preview. Action and sound tracks are not played by this preview. */
@EventBusSubscriber(modid = "realwalkers", value = Dist.CLIENT)
public final class GodoneFilmPreview {
    private static final String[] CAPTIONS = {
        "闻照：给您留了开关。", "制械神：好了。",
        "闻照：那您试一下？", "制械神：我能造它，用不了它。",
        "制械神：刚才那道缝是我补的。", "制械神：旁边那个开关，得你来按。",
        "", "制械神：停。听见左边那声没？", "制械神：等你停稳了，我再修。"
    };
    private static final double[] CUES = {0.8, 4.3, 6.0, 7.8, 10, 12, 14.6, 17, 20};
    private static final double LENGTH = 23.5;
    private static Playback run;

    private record Playback(ClientLevel level, long start, Vec3 anchor, Vec3 front, Vec3 side) { }
    public record Frame(Vec3 eye, float yaw, float pitch, double fov) { }
    private record Shot(double start, double end, Vec3 from, Vec3 to, Vec3 subject, double fov) { }
    private static final Shot[] SHOTS = {
        new Shot(0, 4, new Vec3(-2.3,1.45,-2.6),new Vec3(-1.85,1.5,-2.2),new Vec3(0,.85,0),69),
        new Shot(4, 7.5, new Vec3(-.93,.73,-.91),new Vec3(-.77,.72,-.86),new Vec3(.05,.42,0),46),
        new Shot(7.5, 14.4, new Vec3(1.3,1.52,-1.65),new Vec3(1.11,1.62,-1.50),new Vec3(-.17,1.45,.03),55),
        new Shot(14.4, 17, new Vec3(.85,1,-.92),new Vec3(.79,1.04,-.85),new Vec3(.57,1.05,.09),48),
        new Shot(17, LENGTH, new Vec3(-1.85,1.75,-2.25),new Vec3(-2.0,1.77,-2.46),new Vec3(0,.92,0),67)
    };

    @SubscribeEvent
    public static void commands(RegisterClientCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("godonefilm")
            .then(Commands.literal("preview").executes(c -> {
                var m = Minecraft.getInstance();
                if (!m.hasSingleplayerServer() || m.level == null || m.player == null) return 0;
                var front = Vec3.directionFromRotation(0, m.player.getYRot());
                run = new Playback(m.level, System.nanoTime(), m.player.position().add(front.scale(3.5)),
                    front, new Vec3(-front.z,0,front.x));
                return 1;
            }))
            .then(Commands.literal("stop").executes(c -> {run = null; return 1;})));
    }

    private static double time() {
        var m = Minecraft.getInstance();
        if (run == null) return -1;
        if (m.level != run.level || m.player == null) {run = null; return -1;}
        double t = (System.nanoTime() - run.start) * 1e-9;
        if (t >= LENGTH || m.screen instanceof net.minecraft.client.gui.screens.PauseScreen) {
            run = null; return -1;
        }
        return t;
    }

    private static Vec3 world(Playback p, Vec3 v) {
        return p.anchor.add(p.side.scale(v.x)).add(0,v.y,0).add(p.front.scale(v.z));
    }

    public static Frame frame(Camera camera) {
        var m = Minecraft.getInstance();
        if (camera != m.gameRenderer.getMainCamera()) return null;
        double t = time();
        if (t < 0) return null;
        for (Shot s : SHOTS) if (t < s.end) {
            double u = Math.clamp((t-s.start)/(s.end-s.start),0,1);
            u = u*u*(3-2*u);
            Vec3 eye = world(run,s.from.lerp(s.to,u)), d = world(run,s.subject).subtract(eye);
            return new Frame(eye,(float)Math.toDegrees(Math.atan2(-d.x,d.z)),
                (float)Math.toDegrees(-Math.atan2(d.y,Math.hypot(d.x,d.z))),s.fov);
        }
        return null;
    }

    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov e) {
        var f = frame(e.getCamera());
        if (f != null) e.setFOV(f.fov);
    }

    @SubscribeEvent
    public static void captions(RenderGuiEvent.Post e) {
        double t = time();
        if (t < 0) return;
        var g = e.getGuiGraphics();
        int w=g.guiWidth(), h=g.guiHeight(), bar=Math.max(24,h/10);
        g.fill(0,0,w,bar,0xff0c1015); g.fill(0,h-bar,w,h,0xff0c1015);
        var font = Minecraft.getInstance().font;
        g.drawString(font, Component.literal("GODONE · 第一次试机  /  镜头预览"), 10, (bar-8)/2, 0xffe1cda5, false);
        for (int i=CUES.length-1; i>=0; i--) if (t>=CUES[i]) {
            if (!CAPTIONS[i].isEmpty()) g.drawCenteredString(font, CAPTIONS[i], w/2, h-(bar+8)/2, 0xffeee8db);
            break;
        }
    }
}
