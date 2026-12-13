package dev.aeroprobe;
import java.nio.file.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="aeroprobe")
public final class MechanicalWallViewOnly {
    private static final Path START=Path.of(".mechanical-viewonly"), CLEAR=Path.of(".mechanical-viewonly-camera"), END=Path.of(".mechanical-viewonly-end");
    private static ServerPlayer player;
    private static Vec3 original;
    private static boolean active,finished,fly,mayfly,inv;
    private static float yaw,pitch;
    private static long beforeDay,beforeGame;
    @SubscribeEvent public static void tick(ServerTickEvent.Post ev){
        if(finished||!Boolean.getBoolean("realwalkers.mechanicalWallViewOnly"))return;
        var s=ev.getServer();var w=s.overworld();
        if(s.isDedicatedServer()||s.getPlayerCount()!=1||s.getTickCount()<180||w.getSeed()!=162601||!"Qicheng".equals(s.getWorldData().getLevelName()))return;
        if(active&&Files.isRegularFile(END)){
            player.connection.teleport(original.x,original.y,original.z,yaw,pitch);
            var a=player.getAbilities();a.flying=fly;a.mayfly=mayfly;a.invulnerable=inv;player.onUpdateAbilities();
            w.setDayTime(beforeDay+Math.max(0,w.getGameTime()-beforeGame));active=false;finished=true;return;
        }
        if(active||!Files.isRegularFile(START)||!Files.isRegularFile(Path.of("evidence/mechanical-ring-anvil-verified.json")))return;
        player=s.getPlayerList().getPlayers().getFirst();
        original=player.position();yaw=player.getYRot();pitch=player.getXRot();
        // Both older aerial viewpoints were test cameras, not construction/player spawn.
        if(original.x < -8000 && original.y>300){original=new Vec3(-4038.5,98.1,12306.5);yaw=90;pitch=10;}
        var a=player.getAbilities();fly=a.flying;mayfly=a.mayfly;inv=a.invulnerable;
        a.flying=true;a.mayfly=true;a.invulnerable=true; player.onUpdateAbilities();
        beforeDay=w.getDayTime();beforeGame=w.getGameTime();w.setDayTime(5100);
        player.connection.teleport(-8825.5,315,12487.5,0,90);
        active=true;
    }
    @EventBusSubscriber(modid="aeroprobe",value=net.neoforged.api.distmarker.Dist.CLIENT)
    public static final class Camera {
        static Integer originalFov;
        static int stable;
        @SubscribeEvent public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post e){
            if(!Boolean.getBoolean("realwalkers.mechanicalWallViewOnly"))return;
            var m=net.minecraft.client.Minecraft.getInstance();
            if(Files.isRegularFile(END)&&originalFov!=null){m.options.fov().set(originalFov);originalFov=null;return;}
            if(!active||m.player==null||m.screen!=null||Math.abs(m.player.getX()+8825.5)>1.0)return;
            if(originalFov==null){originalFov=m.options.fov().get();m.options.fov().set(99);}
            if(m.levelRenderer.countRenderedSections()<60){stable=0;return;}
            if(++stable==120)try{Files.writeString(CLEAR,"game and whole-wall survey camera ready\n",StandardOpenOption.CREATE_NEW);}catch(Exception ignored){}
        }
    }
}
