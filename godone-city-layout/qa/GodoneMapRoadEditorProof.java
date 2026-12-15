package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import dev.realwalkers.city.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Opt-in once per client process. Uses the editor's real controls; never calls the writer directly. */
@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
public final class GodoneMapRoadEditorProof {
    private static final boolean ARMED=Boolean.getBoolean("godone.mapRoad.proof");
    private static final String PATH=System.getProperty("godone.mapRoad.proof.dir","");
    private static final boolean QUIT=Boolean.getBoolean("godone.mapRoad.proof.quit");
    private static final boolean DRAFT_ONLY=Boolean.getBoolean("godone.mapRoad.proof.draftOnly");
    private static int state,age;
    private static float restoreYaw,restorePitch;
    private static boolean aimed;
    private static GodoneMapRoadEditor.Editor screen;
    private static List<RoadSurfacePlanner.Point> chosen;
    private static Path dir;
    private static void fail(String reason){
        state=9;LogUtils.getLogger().warn("GODONE_MAP_ROAD_UI_QA_FAILED {}",reason);
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post ignored){
        if(!ARMED||state>=9)return;
        var mc=Minecraft.getInstance();
        var level=mc.level;var user=mc.player;var integrated=mc.getSingleplayerServer();
        if(user==null||level==null||integrated==null||!user.isCreative())return;
        try{
            if(state==0){
                if(mc.screen!=null||!user.onGround())return;
                if(!(integrated.overworld().getChunkSource().getGenerator() instanceof FlatLevelSource)){fail("not flat");return;}
                if(!PATH.matches("/tmp/[A-Za-z0-9._-]+")||!Files.isDirectory(Path.of(PATH))){fail("isolated QA output directory not explicitly configured");return;}
                dir=Path.of(PATH);
                if(!Files.isRegularFile(dir.resolve("run-map-road-ui.request")))return;
                // Probe real client grass in a few nearby, loaded candidate rectangles. The server completely revalidates.
                for(int xSign:new int[]{1,-1})for(int zSign:new int[]{1,-1}){
                    int x=user.getBlockX(),z=user.getBlockZ();
                    var q=List.of(new RoadSurfacePlanner.Point(x+xSign*7,z+zSign*6),
                        new RoadSurfacePlanner.Point(x+xSign*24,z+zSign*6),new RoadSurfacePlanner.Point(x+xSign*24,z+zSign*13));
                    if(chosen==null&&MapRoadEditorPlan.footprint(q,0).stream().allMatch(p->{
                        var at=p.point(); var c=level.getChunkSource().getChunk(at.x()>>4,at.z()>>4,ChunkStatus.FULL,false);
                        if(c==null)return false;
                        int y=c.getHeight(Heightmap.Types.WORLD_SURFACE,at.x()&15,at.z()&15);
                        var surface=c.getBlockState(new BlockPos(at.x(),y,at.z()));
                        return surface.is(Blocks.GRASS_BLOCK)||(DRAFT_ONLY&&surface.is(Blocks.COARSE_DIRT));
                    }))chosen=q;
                }
                if(chosen==null){if(++age>240)fail("no fully visible new grass-only footprint near the player");return;}
                GodoneMapRoadEditor.open(mc);
                if(!(mc.screen instanceof GodoneMapRoadEditor.Editor ui)){fail("real F8 editor entry did not open");return;}
                screen=ui;if(DRAFT_ONLY)ui.proofDraftOnly();state=1;age=0;return;
            }
            if(state<5 && mc.screen!=screen){fail("editor closed before proof");return;}
            if(state==1 && ++age>20){
                for(var p:chosen)if(!screen.proofMapClick(p)){fail("route waypoint outside actual viewport");return;}
                var last=chosen.getLast();
                var intentionalExtra=new RoadSurfacePlanner.Point(last.x(),last.z()+3);
                if(!screen.proofMapClick(intentionalExtra)||screen.proofCount()!=4||!screen.proofUndoClick()||!screen.proofPoints().equals(chosen)){
                    fail("actual click/undo did not preserve three route points");return;
                }
                if(!screen.proofUndoClick()||screen.proofCount()!=2||!screen.proofMapClick(last)||!screen.proofPoints().equals(chosen)||!screen.proofHasTemplate()){
                    fail("actual third-point restoration failed or no template outline");return;
                }
                state=2;return;
            }
            if(state==3){
                if(!screen.proofConfirmClick()){fail("actual confirm UI button didn't accept click");return;}
                state=4;age=0;return;
            }
            if(state==4){
                String status=screen.proofStatus();
                if(status.startsWith("铺设并回读通过")){
                    state=5;mc.setScreen(null);age=0;
                    // Temporary client camera yaw only; position and game mode are untouched.
                    var mid=chosen.get(1);
                    restoreYaw=user.getYRot();restorePitch=user.getXRot();aimed=true;
                    user.setYRot((float)Math.toDegrees(Math.atan2(user.getX()-mid.x()-.5,mid.z()+.5-user.getZ())));
                    user.setXRot(15);
                    LogUtils.getLogger().info("GODONE_MAP_ROAD_UI_QA_CLICK_UNDO_RESTORE_CONFIRM_OK");
                }else if(status.startsWith("停止铺设")||++age>600){fail(status);}return;
            }
            if(state==5&&++age>25){state=6;return;}
            if(state==8){
                if(mc.screen==screen)mc.setScreen(null);
                state=9;LogUtils.getLogger().info("GODONE_MAP_ROAD_DRAFT_ONLY_SCREENSHOT no_confirm=true no_block_writes=true");
                if(QUIT)mc.stop();
                return;
            }
            if(state==7&&++age>60){state=9;if(QUIT)mc.stop();}
        }catch(RuntimeException ex){fail(ex.toString());}
    }
    @SubscribeEvent public static void capture(RenderFrameEvent.Post ignored){
        if(!ARMED||(state!=2&&state!=6))return;
        var mc=Minecraft.getInstance();Path path=dir.resolve(state==2?"godone-map-road-draft-ui.png":"godone-map-road-world-after-readback.png");
        try(var s=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
            s.writeToFile(path);
            if(state==6&&aimed&&mc.player!=null){mc.player.setYRot(restoreYaw);mc.player.setXRot(restorePitch);aimed=false;}
            state=state==2?(DRAFT_ONLY?8:3):7;
        }catch(Exception err){fail(err.toString());}
    }
}
