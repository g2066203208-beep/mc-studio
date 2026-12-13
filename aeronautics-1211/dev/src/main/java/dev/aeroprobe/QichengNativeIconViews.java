package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Short same-save material checks; does not edit either city. */
@EventBusSubscriber(modid="aeroprobe")
public final class QichengNativeIconViews {
    private static final boolean ARM=Boolean.getBoolean("realwalkers.nativeIconViews");
    private static final double[][] CENTERS={{-8830.5,12487.5,210,153},{-4064.5,12329.5,204,132}};
    private static volatile int scene=-1;
    private static int elapsed;
    private static boolean restored,done;
    private static Vec3 start;
    private static float yaw,pitch;
    private static boolean fly,mayfly,invulnerable;
    private static long clock,tickStart;
    private static Path marker(String word,int n){return Path.of(".native-icons-"+n+"-"+word);}
    private static void view(ServerPlayer p,double shift) {
        var c=CENTERS[scene];
        double r=shift-.15,dx=Math.cos(r)*c[2],dz=Math.sin(r)*c[2];
        float heading=(float)Math.toDegrees(Math.atan2(dx,-dz));
        p.connection.teleport(c[0]+dx,c[3],c[1]+dz,heading,12f);
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        if(!ARM||restored)return;
        var s=e.getServer();var level=s.overworld();
        if(s.isDedicatedServer()||s.getPlayerCount()!=1||s.getTickCount()<180||
            level.getSeed()!=162601||!"Qicheng".equals(s.getWorldData().getLevelName()))return;
        var p=s.getPlayerList().getPlayers().getFirst();
        try{
            if(scene<0){
                start=p.position();yaw=p.getYRot();pitch=p.getXRot();
                var a=p.getAbilities();fly=a.flying;mayfly=a.mayfly;invulnerable=a.invulnerable;
                a.flying=a.mayfly=a.invulnerable=true;p.onUpdateAbilities();
                clock=level.getDayTime();tickStart=level.getGameTime();level.setDayTime(4200);
                scene=0;view(p,0);return;
            }
            if(Files.exists(Path.of(".native-icons-stop"))){
                var a=p.getAbilities();a.flying=fly;a.mayfly=mayfly;a.invulnerable=invulnerable;
                p.onUpdateAbilities();p.connection.teleport(start.x,start.y,start.z,yaw,pitch);
                level.setDayTime(clock+Math.max(0,level.getGameTime()-tickStart));restored=true;return;
            }
            if(done&&scene==0&&Files.exists(marker("advance",0))){
                done=false;scene=1;elapsed=0;view(p,0);return;
            }
            if(done||!Files.exists(marker("record",scene)))return;
            if(++elapsed%3==0)view(p,Math.min(1,elapsed/240.0)*.23);
            if(elapsed>=240){
                Files.writeString(marker("done",scene),"native material view completed\n",StandardOpenOption.CREATE_NEW);
                LogUtils.getLogger().info("JJ_NATIVE_ICON_VIEW complete scene={}",scene);
                done=true;
            }
        }catch(Exception ex){LogUtils.getLogger().error("JJ_NATIVE_ICON_VIEW",ex);}
    }
    @EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
    public static final class Client {
        private static int count,last=-1;
        @SubscribeEvent public static void tick(ClientTickEvent.Post e){
            int n=scene;
            if(!ARM||n<0||Files.exists(marker("ready",n)))return;
            var m=Minecraft.getInstance();
            if(last!=n){count=0;last=n;}
            boolean ready=m.player!=null&&m.screen==null&&Math.abs(m.player.getX()-CENTERS[n][0]-CENTERS[n][2]*Math.cos(-.15))<2
                 &&m.levelRenderer.countRenderedSections()>=28&&(n==1||NativeTerritoryIcons.gearReady(m));
            count=ready?count+1:0;
            if(count==140)try{Files.writeString(marker("ready",n),"native terrain and material ready\n",StandardOpenOption.CREATE_NEW);}catch(Exception ignored){}
        }
    }
}
