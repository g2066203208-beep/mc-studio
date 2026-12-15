package dev.aeroprobe;

import dev.realwalkers.city.CityStartupAdapter;
import dev.realwalkers.city.FlatRoadPedestrian;
import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Camera-only opt-in proof; it does not spawn, steer, teleport or move either NPC. */
@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
public final class RoadNpcProof {
    private record Camera(ServerPlayer viewer,Vec3 old,float yaw,float pitch,GameType mode,Vec3 at,int center){}
    private static final String DIR=System.getProperty("godone.flatRoadPedestrians.proof","");
    private static final boolean REQUIRE_SHADER=Boolean.getBoolean("godone.flatRoadPedestrians.shaderProof");
    private static volatile int frameRequested=-1, frameSaved=-1;
    private static Camera camera,mixedCamera;
    private static boolean mixedCameraUsed,mixedCaptured;
    private static boolean attempted;
    private static volatile boolean cameraDone,clientReady;
    private static int closeDelay;
    private static int elapsed,age;
    private static double a,b;
    @SubscribeEvent public static void prepare(ServerTickEvent.Post e){
        if(!DIR.matches("/tmp/[A-Za-z0-9._-]+"))return;
        var s=e.getServer();var l=s.overworld();
        if(!CityStartupAdapter.isCanonicalWorld(s)||s.getPlayerCount()!=1||!(l.getChunkSource().getGenerator() instanceof FlatLevelSource))return;
        var p=s.getPlayerList().getPlayers().getFirst();
        if(p.serverLevel()!=l||!p.isAlive())return;
        if(!mixedCameraUsed&&clientReady&&Files.isRegularFile(Path.of(DIR,"mixed-traffic-qa.started"))){
            int center=p.getBlockZ();double y=p.getY();
            var at=new Vec3(23.5,y+7,center+.5);
            mixedCamera=new Camera(p,p.position(),p.getYRot(),p.getXRot(),p.gameMode.getGameModeForPlayer(),at,center);
            p.setGameMode(GameType.SPECTATOR);p.teleportTo(l,at.x,at.y,at.z,90,20);
            p.lookAt(EntityAnchorArgument.Anchor.EYES,new Vec3(.5,y+.9,center+.5));
            mixedCameraUsed=true;
        }
        if(camera==null){
            if(attempted||!clientReady||!Files.isRegularFile(Path.of(DIR,"flat-pedestrian-shot.request")))return;
            int center=p.getBlockZ();
            if(Math.abs(p.getBlockX())>35||Math.abs(center)>1900||
                !l.hasChunk(0,(center-20)>>4)||!l.hasChunk(0,(center+20)>>4))return;
            attempted=true;age=elapsed=0;
            double x=p.getX()<0?-18.5:18.5,y=p.getY();
            var at=new Vec3(x,y+7.5,center+.5);
            var target=new Vec3(.5,y+1.5,center+.5);
            camera=new Camera(p,p.position(),p.getYRot(),p.getXRot(),p.gameMode.getGameModeForPlayer(),at,center);
            p.setGameMode(GameType.SPECTATOR);
            p.teleportTo(l,at.x,at.y,at.z,x<0?-90:90,22);
            p.lookAt(EntityAnchorArgument.Anchor.EYES,target);
            return;
        }
        if(++age>900){System.err.println("GODONE_ROAD_NPC_PROOF_TIMED_OUT");restore();return;}
        int center=camera.center;
        double floor=camera.old.y;
        var actors=l.getEntitiesOfClass(FlatRoadPedestrian.class,new AABB(-6,floor-3,center-42,6,floor+7,center+42));
        if(actors.size()!=2||actors.getFirst().skinIndex()==actors.getLast().skinIndex())return;
        var n=actors.getFirst().skinIndex()==0?actors.getFirst():actors.getLast();
        var m=actors.getFirst().skinIndex()==0?actors.getLast():actors.getFirst();
        if(elapsed++==0){a=n.getZ();b=m.getZ();}
        double south=a-n.getZ(),north=m.getZ()-b;
        boolean wasApart=a>b+4;
        if(frameRequested<0&&south>(REQUIRE_SHADER?1.3:4)&&north>(REQUIRE_SHADER?1.3:4))frameRequested=0;
        if(frameSaved==0&&frameRequested==0&&south>(REQUIRE_SHADER?4.5:11)&&north>(REQUIRE_SHADER?4.5:11))frameRequested=1;
        if(frameSaved==1&&(!wasApart||n.getZ()<m.getZ())){
            System.out.println("GODONE_ROAD_NPC_NATIVE_"+(wasApart?"MEET":"MOVING")+" southward="+south+" northward="+north+" teleported_npcs=0");
            restore();
        }
    }
    @SubscribeEvent public static void shot(RenderFrameEvent.Post event){
        var c=camera;
        var mc=Minecraft.getInstance();
        if(!clientReady&&(!REQUIRE_SHADER||shaderActive())&&DIR.matches("/tmp/[A-Za-z0-9._-]+")&&mc.level!=null&&mc.player!=null&&mc.screen==null&&mc.getOverlay()==null){
            try {
                Files.writeString(Path.of(DIR,"npc-renderer-ready.trigger"),"actual-world frame ready\n");
                clientReady=true;
            }catch(java.io.IOException bad){System.err.println("GODONE_ROAD_NPC_RENDER_READY_FAILED "+bad);}
        }
        if(!mixedCaptured&&mixedCamera!=null&&mc.level!=null&&mc.player!=null&&mc.screen==null&&mc.getOverlay()==null
            &&mc.player.position().distanceToSqr(mixedCamera.at)<2&&Files.isRegularFile(Path.of(DIR,"traffic-motion-frame.request"))){
            try(var im=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
                im.writeToFile(Path.of(DIR,"godone-real-road-walk-push-pull.png"));mixedCaptured=true;
                Files.writeString(Path.of(DIR,"stop-flat-pedestrians.request"),"mixed QA captured");
                System.out.println("GODONE_TRAFFIC_MIXED_SNAPSHOT real_world=true");
            }catch(java.io.IOException bad){System.err.println("GODONE_TRAFFIC_MIXED_SNAPSHOT_FAILED "+bad);}
        }
        if(c==null||frameRequested<0||frameRequested==frameSaved)return;
        if(mc.level==null||mc.player==null||mc.screen!=null||mc.player.position().distanceToSqr(c.at)>2)return;
        if(!mc.level.hasChunk(0,(c.center-14)>>4)||!mc.level.hasChunk(0,(c.center+14)>>4))return;
        if(REQUIRE_SHADER&&!shaderActive())return;
        int id=frameRequested;
        try(var im=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
            im.writeToFile(Path.of(DIR,"godone-native-pedestrians-"+id+".png"));
            frameSaved=id;
            System.out.println("GODONE_ROAD_NPC_CAPTURE actual_world=true frame="+id+" irisShaderActive="+shaderActive());
        }catch(Exception error){System.err.println("GODONE_ROAD_NPC_CAPTURE_FAILED "+error);}
    }
    private static boolean shaderActive(){
        try {
            var api=Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            var instance=api.getMethod("getInstance").invoke(null);
            return Boolean.TRUE.equals(api.getMethod("isShaderPackInUse").invoke(instance));
        } catch(ReflectiveOperationException|LinkageError unavailable){return false;}
    }
    @SubscribeEvent public static void clientExit(ClientTickEvent.Post event){
        if(!DIR.matches("/tmp/[A-Za-z0-9._-]+"))return;
        if(Files.isRegularFile(Path.of(DIR,"stop-flat-pedestrians.request"))){Minecraft.getInstance().stop();return;}
        if(cameraDone&&Files.isRegularFile(Path.of(DIR,"exit-after-pedestrian-shot.request"))
            &&++closeDelay==40)Minecraft.getInstance().stop();
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){
        var m=mixedCamera;mixedCamera=null;
        if(m!=null){
            m.viewer.teleportTo(m.viewer.serverLevel(),m.old.x,m.old.y,m.old.z,m.yaw,m.pitch);
            m.viewer.setGameMode(m.mode);
            System.out.println("GODONE_TRAFFIC_MIXED_CAMERA_RESTORED");
        }
        restore();
    }
    private static void restore(){
        if(camera==null)return;
        var c=camera;camera=null;
        c.viewer.teleportTo(c.viewer.serverLevel(),c.old.x,c.old.y,c.old.z,c.yaw,c.pitch);
        c.viewer.setGameMode(c.mode);
        cameraDone=true;
        System.out.println("GODONE_ROAD_NPC_CAMERA_RESTORED");
    }
}
