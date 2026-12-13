package dev.aeroprobe;
import java.nio.file.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import com.mojang.logging.LogUtils;

@EventBusSubscriber(modid="aeroprobe")
public final class MechanicalLowOrbit {
    private static final Path ARM=Path.of(".mechanical-low-orbit"), GO=Path.of(".mechanical-low-orbit-recording"),
      DONE=Path.of(".mechanical-low-orbit-finished"), STOP=Path.of(".mechanical-low-orbit-stop"), READY=Path.of(".mechanical-low-orbit-ready");
    private static final boolean VILLAGE=Boolean.getBoolean("realwalkers.villageBorderOrbit");
    private static final double X=VILLAGE?-4064.5:-8830.5,Z=VILLAGE?12329.5:12487.5,R=VILLAGE?221:237;
    private static final double CAMERA_Y=VILLAGE?149:171;
    private static final int TICKS=1650;
    private static ServerPlayer p;
    private static Vec3 old;
    private static float yaw,pitch;
    private static long day0,time0;
    private static boolean fly,mayfly,invuln;
    private static volatile boolean prepared,prewarmed;
    private static int prewarmTick;
    private static int running;
    private static boolean complete,restored;
    private static void camera(double turn){
        double a=turn*2*Math.PI, x=X+Math.cos(a)*R,z=Z+Math.sin(a)*R;
        float dir=(float)Math.toDegrees(Math.atan2(x-X,Z-z));
        p.connection.teleport(x,CAMERA_Y,z,dir,12f);
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(!Boolean.getBoolean("realwalkers.mechanicalLowOrbit")||!Files.isRegularFile(ARM)||restored)return;
        var s=e.getServer();var w=s.overworld();
        if(s.isDedicatedServer()||s.getPlayerCount()!=1||s.getTickCount()<180||w.getSeed()!=162601||!"Qicheng".equals(s.getWorldData().getLevelName()))return;
        try{
            if(!prepared){
                if(!Files.isRegularFile(Path.of("evidence/mechanical-ring-anvil-verified.json")))return;
                p=s.getPlayerList().getPlayers().getFirst();
                old=p.position();yaw=p.getYRot();pitch=p.getXRot();
                var a=p.getAbilities();fly=a.flying;mayfly=a.mayfly;invuln=a.invulnerable;a.flying=a.mayfly=a.invulnerable=true;p.onUpdateAbilities();
                day0=w.getDayTime();time0=w.getGameTime();w.setDayTime(4200);
                camera(0);prepared=true;return;
            }
            if(Files.isRegularFile(STOP)){
                var a=p.getAbilities();a.flying=fly;a.mayfly=mayfly;a.invulnerable=invuln;p.onUpdateAbilities();
                p.connection.teleport(old.x,old.y,old.z,yaw,pitch);
                w.setDayTime(day0+Math.max(0,w.getGameTime()-time0));
                restored=true;return;
            }
            if(!prewarmed){
                int elapsed=++prewarmTick;
                if(elapsed%120==0){
                    int step=elapsed/120;
                    camera(step<=8?step/8.0:0.0);
                    if(step==9){
                      prewarmed=true;
                      LogUtils.getLogger().info("MECH_LOW_ORBIT native wall sides prewarmed before recording");
                    }
                }
                return;
            }
            if(complete||!Files.isRegularFile(GO))return;
            if(++running%3==0||running>=TICKS)camera(Math.min(running,TICKS)/(double)TICKS);
            if(running>=TICKS){
                Files.writeString(DONE,"360-degree camera moved through "+running+" ticks, final waypoint equals initial\n",StandardOpenOption.CREATE_NEW);
                LogUtils.getLogger().info("MECH_LOW_ORBIT 360 complete");
                complete=true;
            }
        }catch(Exception ex){
            LogUtils.getLogger().error("MECH_LOW_ORBIT failure",ex);
            try{Files.writeString(DONE,"FAILED "+ex+"\n");}catch(Exception ignored){}
            complete=true;
        }
    }
    @EventBusSubscriber(modid="aeroprobe",value=net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class Camera {
        private static int stable;
        @SubscribeEvent public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post e){
            if(!prewarmed||Files.exists(READY))return;
            var m=net.minecraft.client.Minecraft.getInstance();
            boolean ok=m.player!=null&&m.screen==null&&Math.abs(m.player.getX()-(X+R))<2&&m.levelRenderer.countRenderedSections()>=28;
            stable=ok?stable+1:0;
            if(stable==130)try{Files.writeString(READY,"camera ready on the east, below cloud ceiling\n",StandardOpenOption.CREATE_NEW);}catch(Exception ignored){}
        }
    }
}
