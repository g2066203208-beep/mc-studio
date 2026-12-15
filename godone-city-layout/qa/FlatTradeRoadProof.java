package dev.aeroprobe;
import dev.realwalkers.city.CityStartupAdapter;
import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
public final class FlatTradeRoadProof {
    private static final String D=System.getProperty("godone.flatTradeRoad.dir","");
    private static final int[] CAMP={1975,0,-1975};
    private static final double[] CAM_Z={1948,33,-1948};
    private static final String[] NAME={"01-qicheng-gate","02-midpoint","03-mechanical-gate"};
    private static int phase,age,shot;
    private static volatile boolean ready,took;
    private static ServerPlayer player;
    private static Vec3 start;
    private static float yaw,pitch;
    private static GameType mode;
    private static boolean gui;
    @SubscribeEvent public static void tick(ClientTickEvent.Post ignored){
        if(!D.matches("/tmp/[A-Za-z0-9._-]+")||phase==9)return;
        var mc=Minecraft.getInstance();var s=mc.getSingleplayerServer();
        if(s==null||mc.level==null||mc.player==null)return;
        var root=Path.of(D);
        if(phase==0){
            if(Files.isRegularFile(root.resolve("flat-road-stop.txt"))){phase=9;mc.stop();return;}
            if(!Files.isRegularFile(root.resolve("flat-road-complete.tsv"))||!CityStartupAdapter.isCanonicalWorld(s))return;
            phase=1;gui=mc.options.hideGui;mc.options.hideGui=true;
            var id=mc.player.getUUID();
            s.execute(()->{
                player=s.getPlayerList().getPlayer(id); if(player==null)return;
                start=player.position();mode=player.gameMode.getGameModeForPlayer();yaw=player.getYRot();pitch=player.getXRot();player.setGameMode(GameType.SPECTATOR);open();
            });
            return;
        }
        if(phase==1){
            if(++age>440||took){
                if(age>440){System.err.println("GODONE_FLAT_ROAD_PROOF_CAPTURE_TIMEOUT "+shot);phase=8;close();return;}
                if(++shot>=NAME.length){phase=8;close();return;}
                age=0;took=false;ready=false;s.execute(FlatTradeRoadProof::open);
            }
            if(age==80)ready=true;
        }else if(phase==8&&++age>50){phase=9;mc.options.hideGui=gui;mc.stop();}
    }
    private static void open(){
        player.teleportTo(player.serverLevel(),12,-49,CAM_Z[shot],shot==0?25:155,22);
    }
    private static void close(){
        age=0;ready=false;
        if(player!=null&&start!=null)player.server.execute(()->{
            player.teleportTo(player.serverLevel(),start.x,start.y,start.z,yaw,pitch);player.setGameMode(mode);
        });
    }
    @SubscribeEvent public static void render(RenderFrameEvent.Post ignored){
        if(!ready||took)return;
        var mc=Minecraft.getInstance();
        if(mc.player==null||mc.level==null||mc.screen!=null||Math.abs(mc.player.getZ()-CAM_Z[shot])>1)return;
        int z=CAMP[shot]+(shot==2?1:-1);
        for(int x=-6;x<=6;x++){
            if(!mc.level.hasChunk(x>>4,z>>4)||!mc.level.getBlockState(new BlockPos(x,-61,z)).is(Blocks.COARSE_DIRT))return;
        }
        try(var nativeImage=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
            nativeImage.writeToFile(Path.of(D,"flat-road-"+NAME[shot]+".png"));
            took=true;
        }catch(Exception e){System.err.println("GODONE_FLAT_ROAD_PROOF_CAPTURE_FAILED "+e);}
    }
}
