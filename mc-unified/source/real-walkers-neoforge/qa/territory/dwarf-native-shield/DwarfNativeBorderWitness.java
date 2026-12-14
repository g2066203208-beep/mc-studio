package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Records the first actual original-save anvil screen along the dwarf valley apron. No terrain writes. */
@EventBusSubscriber(modid="aeroprobe")
public final class DwarfNativeBorderWitness {
    static final boolean ON=Boolean.getBoolean("godone.dwarfBorderWitness");
    static final Path OUT=Path.of(System.getProperty("godone.dwarfFilm","evidence/godone-dwarf-boundary-674"));
    static ServerPlayer camera;static GameType oldMode;static Vec3 home;
    static float yaw,pitch;static long oldDay,oldGame,armed,recorded;
    static double fromY,toY;static volatile boolean positioned;
    static volatile boolean done;
    private DwarfNativeBorderWitness(){}
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        var s=event.getServer();var w=s.overworld();long t=s.getTickCount();
        if(!ON||done||s.getPlayerCount()!=1||t<140||w.getSeed()!=162601||!"Qicheng".equals(s.getWorldData().getLevelName()))return;
        try{
            if(camera==null){
                Files.createDirectories(OUT);
                camera=s.getPlayerList().getPlayers().getFirst();home=camera.position();oldMode=camera.gameMode.getGameModeForPlayer();
                yaw=camera.getYRot();pitch=camera.getXRot();oldDay=w.getDayTime();oldGame=w.getGameTime();w.setDayTime(4200);
                camera.setGameMode(GameType.SPECTATOR);
                camera.connection.teleport(-8624.5,455.4,9085.5,180,8);
                armed=t;return;
            }
            if(t-armed==60){
                fromY=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,-8625,9086)+34.0;
                toY=w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,-8590,9084)+34.0;
                if(Math.abs(toY-fromY)>18)toY=fromY;
                camera.connection.teleport(-8624.5,fromY,9084.5,180,9);
                positioned=true;
            }
            if(t-armed>130&&Files.isRegularFile(OUT.resolve("recording"))&&recorded==0)recorded=t;
            if(recorded!=0&&t-recorded<190&&t%2==0){
                double f=(t-recorded)/190.0;
                camera.connection.teleport(-8624.5+34*f,fromY+(toY-fromY)*f,9084.5,180,9);
            }
            if(recorded>0&&t-recorded>=190&&!Files.isRegularFile(OUT.resolve("shot-done"))){
                Files.writeString(OUT.resolve("result.txt"),"Native anvil preview in original Qicheng; shader disabled; formal complete edge file; filmed from just outside the southern stretch\n");
                Files.writeString(OUT.resolve("shot-done"),"dwarf transparent anvil boundary");
            }
            if(Files.isRegularFile(OUT.resolve("capture-done"))||t-armed>1200){restore(w);done=true;}
        }catch(Exception ex){LogUtils.getLogger().error("Dwarf boundary filming stopped",ex);restore(w);done=true;}
    }
    private static void restore(net.minecraft.server.level.ServerLevel w){
        if(camera!=null){camera.connection.teleport(home.x,home.y,home.z,yaw,pitch);camera.setGameMode(oldMode);}
        w.setDayTime(oldDay+Math.max(0,w.getGameTime()-oldGame));
    }
    @EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
    public static final class Client{
        private static int stable;private static boolean hidden,old;
        @SubscribeEvent public static void tick(ClientTickEvent.Post e){
            if(!ON)return;var mc=Minecraft.getInstance();
            if(done){if(hidden)mc.options.hideGui=old;mc.stop();return;}
            if(hidden||!positioned||mc.player==null||mc.screen!=null||Math.abs(mc.player.getZ()-9084.5)>1||mc.levelRenderer.countRenderedSections()<12)return;
            if(++stable<42)return;
            try{
                var iris=Files.readString(Path.of("config","iris.properties"));
                if(!iris.lines().anyMatch("enableShaders=false"::equals)||!NativeTerritoryIcons.anvilReady(mc))return;
                old=mc.options.hideGui;mc.options.hideGui=true;hidden=true;
                Files.writeString(OUT.resolve("ready"),"Iris shader pack disabled and native anvil ready");
            }catch(Exception ex){LogUtils.getLogger().warn("Dwarf boundary recorder not ready",ex);}
        }
    }
}
