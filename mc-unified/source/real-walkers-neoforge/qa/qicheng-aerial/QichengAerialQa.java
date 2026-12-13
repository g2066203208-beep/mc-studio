package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Explicitly armed same-save camera only: no structures, block, rules, or entity edits. */
@EventBusSubscriber(modid="aeroprobe")
public final class QichengAerialQa {
    private static final Path ARM=Path.of(".jj-qicheng-aerial.ready");
    private static final Path GO=Path.of(".jj-qicheng-aerial.record");
    private static ServerPlayer camera;
    private static GameType mode;
    private static ServerLevel level;
    private static Vec3 origin;
    private static float oldYaw,oldPitch;
    private static long oldDay,oldTick,startNanos;
    private static boolean done;
    private static int leg;
    private record Key(double x,double y,double z,double tx,double ty,double tz) {}
    private static final boolean LAKE=Boolean.getBoolean("realwalkers.qichengLakeShowcase");
    private static final Key TOP = LAKE
        ? new Key(-4064,425,12328,-4064,100,12327.99)
        : new Key(-4064,425,12328,-4064,100,12328.01);
    private static final Key SWEEP = LAKE
        ? new Key(-4068,278,12325,-4130,100,12310)
        : new Key(-4055,254,12309,-4060,105,12338);
    private static final Key DETAIL = LAKE
        ? new Key(-4128,159,12317,-4182,84,12329)
        : new Key(-4019,173,12359,-3966,93,12401);
    private static double mix(double a,double b,double t){return a+(b-a)*t;}
    private static void view(Key a,Key b,double t) {
        t=Math.max(0,Math.min(1,t)); t=t*t*(3-2*t);
        double x=mix(a.x,b.x,t), y=mix(a.y,b.y,t), z=mix(a.z,b.z,t);
        double dx=mix(a.tx,b.tx,t)-x,dy=mix(a.ty,b.ty,t)-y,dz=mix(a.tz,b.tz,t)-z;
        float yaw=(float)Math.toDegrees(Math.atan2(-dx,dz));
        float pitch=(float)Math.toDegrees(Math.atan2(-dy,Math.hypot(dx,dz)));
        camera.connection.teleport(x,y,z,yaw,pitch);
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if(done || !Boolean.getBoolean("realwalkers.qichengAerialQa"))return;
        var s=event.getServer();
        if(s.isDedicatedServer() || s.getPlayerCount()!=1 || s.getTickCount()<100 ||
           !"Qicheng".equals(s.getWorldData().getLevelName()) || s.overworld().getSeed()!=162601)return;
        var p=s.getPlayerList().getPlayers().getFirst();
        if(p.serverLevel()!=s.overworld())return;
        if(camera==null) {
            if(!Files.isRegularFile(ARM) || p.isSpectator() || p.isPassenger() || !p.onGround())return;
            camera=p;mode=p.gameMode.getGameModeForPlayer();level=p.serverLevel();
            origin=p.position();oldYaw=p.getYRot();oldPitch=p.getXRot();
            oldDay=level.getDayTime();oldTick=level.getGameTime();
            p.setGameMode(GameType.SPECTATOR);level.setDayTime(3700);
            view(TOP,TOP,0);
            LogUtils.getLogger().info("QICHENG_AERIAL TOP: same save, camera only");
        }
        if(!Files.isRegularFile(ARM)) {restore();return;}
        if(startNanos==0 && Files.isRegularFile(GO)) {
            startNanos=System.nanoTime();
            LogUtils.getLogger().info("QICHENG_AERIAL RECORD");
        }
        if(startNanos==0)return;
        double t=(System.nanoTime()-startNanos)/1e9;
        if(t<7)return;
        if(t<18){view(TOP,SWEEP,(t-7)/11);return;}
        if(t<21) {if(leg==0){view(SWEEP,SWEEP,0);leg=1;} return;}
        if(t<35){view(SWEEP,DETAIL,(t-21)/14);return;}
        if(leg<2){view(DETAIL,DETAIL,0);leg=2;LogUtils.getLogger().info("QICHENG_AERIAL DETAIL");}
        if(t>=45){LogUtils.getLogger().info("QICHENG_AERIAL RECORDED");restore();}
    }
    @SubscribeEvent public static void stopping(ServerStoppingEvent event) {restore();}
    private static void restore() {
        if(camera==null || done)return;
        done=true;
        level.setDayTime(oldDay+Math.max(0,level.getGameTime()-oldTick));
        camera.connection.teleport(origin.x,origin.y,origin.z,oldYaw,oldPitch);
        camera.setGameMode(mode);
        LogUtils.getLogger().info("QICHENG_AERIAL RESTORED normal player and daylight cycle");
    }
}
