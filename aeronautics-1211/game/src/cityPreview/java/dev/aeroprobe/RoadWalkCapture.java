package dev.aeroprobe;

import com.google.gson.Gson;
import java.nio.file.*;
import java.util.concurrent.*;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.GameType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
public final class RoadWalkCapture {
    record Point(int x,int z,int floor,int distance){}
    record Completed(String status,Point[] route){}
    private static Path dir;
    private static Point[] route;
    private static int target=1,frame,lag,attempts;
    private static long began,last;
    private static boolean armed,recording,done;
    private static Process encoder;
    private static volatile GameType originalMode;
    private static CameraType camera;
    private static boolean hud;
    private static final ArrayBlockingQueue<byte[]> queue=new ArrayBlockingQueue<>(2);
    private static final byte[] END={};
    private static boolean idleMapTuned;
    private static void tuneIdleMapForRoad() {
        if(idleMapTuned)return;
        var raw=System.getProperty("godone.city.capture.dir","");
        if(!raw.matches("/tmp/[A-Za-z0-9._-]+")
            ||!Files.isRegularFile(Path.of(raw,"build-intercity-road.request")))return;
        idleMapTuned=true;
        try {
            var type=Class.forName("dev.diorama.Settings");
            var config=type.getMethod("get").invoke(null);
            type.getField("mapSavedChunks").setBoolean(config,false);
            type.getField("minimap").setBoolean(config,false);
            System.out.println("GODONE_ROAD_SESSION_MAP_ONLY Diorama mapSavedChunks/minimap disabled in memory");
        }catch(ReflectiveOperationException|RuntimeException ex){
            System.out.println("GODONE_ROAD_SESSION_MAP_ONLY unavailable: "+ex.getClass().getSimpleName());
        }
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Pre e){
        tuneIdleMapForRoad();
        var mc=Minecraft.getInstance();var p=mc.player;
        if(done||p==null||mc.level==null||mc.getSingleplayerServer()==null)return;
        try{
            if(!armed){
                if(++attempts%20!=0)return;
                var raw=System.getProperty("godone.city.capture.dir","");
                if(!raw.matches("/tmp/[A-Za-z0-9._-]+"))return;
                dir=Path.of(raw);
                if(!Files.isRegularFile(dir.resolve("walk-road.request"))||!Files.isRegularFile(dir.resolve("physical-road-complete.json")))return;
                var r=new Gson().fromJson(Files.readString(dir.resolve("physical-road-complete.json")),Completed.class);
                if(!"COMPLETE".equals(r.status())||r.route().length<1000||r.route().length>18000)throw new IllegalArgumentException("Incomplete route");
                route=r.route();armed=true;
                var first=route[0];var integrated=mc.getSingleplayerServer();var playerId=p.getUUID();
                integrated.execute(()->{
                    var sp=integrated.getPlayerList().getPlayer(playerId);if(sp==null)return;
                    // Set the opening shot at the start only. The whole recorded traversal subsequently uses key input.
                    originalMode=sp.gameMode.getGameModeForPlayer();
                    sp.setGameMode(GameType.CREATIVE);
                    var a=sp.getAbilities();a.flying=false;sp.onUpdateAbilities();
                    sp.teleportTo(integrated.overworld(),first.x+.5,first.floor+1.01,first.z+.5,0,4);
                });
                return;
            }
            if(!recording){
                var first=route[0];
                if(Math.hypot(p.getX()-(first.x+.5),p.getZ()-(first.z+.5))>1.2||mc.screen!=null||!p.onGround())return;
                camera=mc.options.getCameraType();hud=mc.options.hideGui;
                mc.options.setCameraType(CameraType.FIRST_PERSON);mc.options.hideGui=true;
                openEncoder();
                began=System.nanoTime();recording=true;
                System.out.println("GODONE_WALK_FROM_FIRST_GATE points="+route.length+" movement=keyboard no_mid_route_teleport");
            }
            if(!encoder.isAlive())throw new IllegalStateException("MP4 encoder stopped");
            var at=p.position();
            while(target<route.length-1&&dist(at,route[target])<.61){target++;lag=0;}
            if(target==route.length-1&&dist(at,route[target])<.72){
                end(mc,true,"arrived");
                return;
            }
            if(++lag>300)throw new IllegalStateException("Player stalled near route point "+target);
            var q=route[target];
            double dx=q.x+.5-at.x,dz=q.z+.5-at.z;
            float yaw=(float)Math.toDegrees(Math.atan2(-dx,dz));
            p.setYRot(yaw);p.setXRot(7);
            mc.options.keyUp.setDown(true);mc.options.keySprint.setDown(false);
            mc.options.keyJump.setDown(q.floor+1>p.getY()+.28&&p.onGround());
            if(target%500==0&&lag==1)System.out.println("GODONE_WALK_PROGRESS point="+target);
        }catch(Exception ex){end(mc,false,ex.getMessage());}
    }
    private static double dist(Vec3 p,Point q){return Math.hypot(p.x-(q.x+.5),p.z-(q.z+.5));}
    private static void openEncoder() throws java.io.IOException{
        var mp4=dir.resolve("intercity-first-person.mp4");
        encoder=new ProcessBuilder("ffmpeg","-hide_banner","-loglevel","error","-n","-f","rawvideo","-pixel_format","rgb24","-video_size","640x360",
            "-framerate","12","-use_wallclock_as_timestamps","1","-i","-","-copyts","-start_at_zero","-fps_mode","vfr","-c:v","libx264","-threads","3","-preset","veryfast","-crf","30",
            "-profile:v","baseline","-level:v","3.1","-pix_fmt","yuv420p","-movflags","+empty_moov+default_base_moof+frag_keyframe","-g","24",mp4.toString())
            .redirectError(dir.resolve("walk-encoder.log").toFile()).start();
        var t=new Thread(()->{
            try(var stdin=encoder.getOutputStream()){
                for(;;){var b=queue.take();if(b==END)break;stdin.write(b);}
            }catch(Exception ignored){}
            try {int result=encoder.waitFor();Files.writeString(dir.resolve("walk-encode.exit"),Integer.toString(result));}
            catch(Exception ignored){}
        },"Godone continuous road video");t.setDaemon(true);t.start();
    }
    @SubscribeEvent public static void frame(RenderFrameEvent.Post e){
        if(!recording||done)return;
        long now=System.nanoTime();
        if(now-last<83_333_333L||queue.remainingCapacity()==0)return;
        last=now;
        try(var im=Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())){
            if(frame==12||frame>0&&frame%600==0)
                im.writeToFile(dir.resolve(String.format(java.util.Locale.ROOT,"walk-evidence-%05d.png",target)));
            byte[] rgb=new byte[640*360*3];
            for(int y=0;y<360;y++)for(int x=0;x<640;x++){
                int v=im.getPixelRGBA(x*im.getWidth()/640,y*im.getHeight()/360),o=(y*640+x)*3;
                rgb[o]=(byte)(v&255);rgb[o+1]=(byte)((v>>8)&255);rgb[o+2]=(byte)((v>>16)&255);
            }
            if(queue.offer(rgb))frame++;
        }catch(Exception ex){end(Minecraft.getInstance(),false,ex.getMessage());}
    }
    private static void end(Minecraft mc,boolean success,String reason){
        if(done)return;
        done=true;recording=false;mc.options.keyUp.setDown(false);mc.options.keyJump.setDown(false);
        if(camera!=null){mc.options.setCameraType(camera);mc.options.hideGui=hud;}
        var integrated=mc.getSingleplayerServer();var local=mc.player;
        if(originalMode!=null&&integrated!=null&&local!=null){
            var id=local.getUUID();integrated.execute(()->{
                var sp=integrated.getPlayerList().getPlayer(id);if(sp!=null)sp.setGameMode(originalMode);
            });
        }
        if(encoder!=null){while(!queue.offer(END))queue.poll();}
        try{
            Files.writeString(dir.resolve("walk-result.json"),new Gson().toJson(java.util.Map.of("success",success,
                "reason",String.valueOf(reason),"lastRouteIndex",target,"frames",frame,"elapsedMillis",(System.nanoTime()-began)/1_000_000)));
        }catch(Exception ignored){}
        System.out.println("GODONE_WALK_END success="+success+" point="+target+" reason="+reason);
    }
}
