package dev.aeroprobe;

import dev.realwalkers.city.CityStartupAdapter;
import dev.realwalkers.city.FlatWallGallery;
import java.nio.file.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Explicit evidence collector in the single active integrated dev client. */
@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
public final class FlatWallGalleryCapture {
    public static final String REQUEST="flat-wall-gallery-shot.request";
    private static final String DIR=System.getProperty("godone.city.capture.dir","");
    private static final boolean CAPTURE=Boolean.getBoolean("godone.flatWallGallery.capture");
    private record View(String file,int first,int last,double x,int height,int back) {}
    private static final List<View> VIEWS=List.of(
        new View("01-straight-short-corners",1,5,-50,83,25),
        new View("02-corners-halfslab-height-transition",6,10,-41,81,30),
        new View("03-gates-bridgeheads-ends",11,14,-40,69,44),
        new View("04-buttress-tower-assembled",15,17,-40,58,52));
    private record Start(ServerPlayer p,Vec3 at,float yaw,float pitch,GameType mode) {}
    private record Shot(View view,Vec3 position,int floor,Path file) {}
    private static Start origin;
    private static volatile Shot pending,saved;
    private static volatile boolean failed;
    private static Shot current;
    private static int age,index;
    private static boolean started;
    private static Path target;

    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        if(!CAPTURE||!DIR.matches("/tmp/[A-Za-z0-9._-]+"))return;
        var s=event.getServer();
        if(origin!=null&&(s.getPlayerCount()!=1||!origin.p().isAlive()||origin.p().isRemoved())){restore();return;}
        if(s.getPlayerCount()!=1||!CityStartupAdapter.isCanonicalWorld(s)||
           !(s.overworld().getChunkSource().getGenerator() instanceof FlatLevelSource flat))return;
        var p=s.getPlayerList().getPlayers().getFirst();
        if(p.serverLevel()!=s.overworld()||!p.isAlive())return;
        try{
            if(origin==null){
                if(started)return;
                var dir=Path.of(DIR);
                if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)||!Files.isRegularFile(dir.resolve(REQUEST),LinkOption.NOFOLLOW_LINKS))return;
                // Manual arbitration: still defer while explicitly requested F8 / village captures are running.
                if(villageBusy(dir)||roadBusy()||!FlatWallGallery.captureReady(s.overworld()))return;
                started=true;target=dir;index=0;failed=false;
                origin=new Start(p,p.position(),p.getYRot(),p.getXRot(),p.gameMode.getGameModeForPlayer());
                int floor=flat.getBaseHeight(-48,-40,Heightmap.Types.WORLD_SURFACE_WG,s.overworld(),s.overworld().getChunkSource().randomState());
                p.setGameMode(GameType.SPECTATOR);open(floor);return;
            }
            if(failed||++age>450){fail("render not verified before timeout");return;}
            if(saved==current){
                if(++index==VIEWS.size()){
                    restore();
                    Files.writeString(target.resolve("flat-wall-gallery-ready.tsv"),
                        "rendered_views\tverified_gallery_rows\tmode\n4\t17\tnative_client\n",StandardOpenOption.CREATE_NEW);
                    System.out.println("GODONE_FLAT_WALL_GALLERY_CAPTURE_READY png=4 actual_world=true");
                }else open(current.floor());
                return;
            }
            if(age==45)pending=current;
        }catch(Exception ex){started=true;fail(ex.toString());}
    }
    private static boolean villageBusy(Path dir){
        return Boolean.getBoolean("godone.flatVillages.capture")&&Files.isRegularFile(dir.resolve("flat-villages-shot.request"))&&
            (!Files.isRegularFile(dir.resolve("flat-village-qicheng.png"))||!Files.isRegularFile(dir.resolve("flat-village-mechanical.png")));
    }
    private static boolean roadBusy(){
        var d=System.getProperty("godone.mapRoad.proof.dir","");
        if(!Boolean.getBoolean("godone.mapRoad.proof")||!d.matches("/tmp/[A-Za-z0-9._-]+"))return false;
        var dir=Path.of(d);
        return Files.isRegularFile(dir.resolve("run-map-road-ui.request"))&&
            !Files.isRegularFile(dir.resolve("godone-map-road-world-after-readback.png"));
    }
    private static int rowZ(int row){return -40-16*(row-1);}
    private static void open(int floor){
        var v=VIEWS.get(index);int z=(rowZ(v.first())+rowZ(v.last()))/2;
        Vec3 camera=new Vec3(v.x(),floor+v.height(),z+v.back());
        Vec3 d=new Vec3(-50,floor+2,z).subtract(camera).subtract(0,1.62,0);
        var p=origin.p();
        p.teleportTo(p.serverLevel(),camera.x,camera.y,camera.z,
            (float)Math.toDegrees(Math.atan2(-d.x,d.z)),(float)-Math.toDegrees(Math.atan2(d.y,Math.hypot(d.x,d.z))));
        age=0;saved=null;pending=null;
        current=new Shot(v,camera,floor,target.resolve("flat-wall-gallery-"+v.file()+".png"));
    }
    @SubscribeEvent public static void render(RenderFrameEvent.Post ignored){
        var shot=pending;var mc=Minecraft.getInstance();
        if(shot==null||shot==saved||failed||mc.level==null||mc.player==null||mc.screen!=null||
           mc.player.position().distanceToSqr(shot.position())>2)return;
        // Do not shoot empty fog: both rows must exist and have non-air native sample geometry.
        for(int r=shot.view().first();r<=shot.view().last();r++){
            int z=rowZ(r);
            for(int x:new int[]{-74,-26}){
                for(int xg:new int[]{x-19,x,x+19})for(int zg:new int[]{z-6,z,z+6})
                    if(!mc.level.hasChunk(xg>>4,zg>>4))return;
                boolean solid=false;
                for(int dx=-20;dx<=20&&!solid;dx++)for(int dz=-5;dz<=5&&!solid;dz++)
                    for(int y=shot.floor();y<shot.floor()+4;y++)
                        if(!mc.level.getBlockState(new BlockPos(x+dx,y,z+dz)).isAir()){solid=true;break;}
                if(!solid)return;
            }
        }
        try(var img=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
            if(Files.exists(shot.file()))throw new FileAlreadyExistsException(shot.file().toString());
            img.writeToFile(shot.file());saved=shot;
            System.out.println("GODONE_FLAT_WALL_GALLERY_CAPTURE rows="+shot.view().first()+"-"+shot.view().last()+" path="+shot.file());
        }catch(Exception e){failed=true;System.err.println("GODONE_FLAT_WALL_GALLERY_CAPTURE_FAILED "+e);}
    }
    private static void fail(String why){System.err.println("GODONE_FLAT_WALL_GALLERY_CAPTURE_FAILED "+why);restore();}
    @SubscribeEvent public static void stop(ServerStoppingEvent ignored){restore();}
    private static void restore(){
        pending=null;
        if(origin==null)return;
        var o=origin;origin=null;
        if(!o.p().isRemoved()){
            o.p().teleportTo(o.p().serverLevel(),o.at().x,o.at().y,o.at().z,o.yaw(),o.pitch());
            o.p().setGameMode(o.mode());
        }
        System.out.println("GODONE_FLAT_WALL_GALLERY_CAPTURE CAMERA_RESTORED");
    }
}
