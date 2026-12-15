package dev.aeroprobe;
import dev.realwalkers.city.*;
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
public final class FlatTerritoryProof {
    private static final String D=System.getProperty("godone.flatTerritory.proof.dir","");
    private static int phase,age,index;
    private static ServerPlayer sp;
    private static Vec3 old;
    private static float yaw,pitch;
    private static GameType mode;
    private static boolean hud,ready,saved;
    @SubscribeEvent public static void tick(ClientTickEvent.Post ignored){
        if(!D.matches("/tmp/[A-Za-z0-9._-]+")||phase==9)return;
        var mc=Minecraft.getInstance();var s=mc.getSingleplayerServer();
        if(s==null||mc.level==null||mc.player==null)return;
        if(phase==0){
            if(!CityStartupAdapter.isCanonicalWorld(s)||!Files.isRegularFile(Path.of(D,"flat-territory-proof.request")))return;
            if(!"qicheng".equals(FlatTerritoryState.ownerAt(s,0,1975))||!"mechanical".equals(FlatTerritoryState.ownerAt(s,0,-1975))) {
                if(++age>250){System.err.println("GODONE_FLAT_TERRITORY_PROOF_BOUNDARY_NOT_LOADED");phase=9;mc.stop();}
                return;
            }
            if(FlatTerritoryState.ownerAt(s,0,0)!=null){phase=9;mc.stop();return;}
            phase=1;age=0;hud=mc.options.hideGui;mc.options.hideGui=true;
            var id=mc.player.getUUID();s.execute(()->{
                sp=s.getPlayerList().getPlayer(id);if(sp==null)return;
                old=sp.position();yaw=sp.getYRot();pitch=sp.getXRot();mode=sp.gameMode.getGameModeForPlayer();
                sp.setGameMode(GameType.SPECTATOR);move();
            });
            return;
        }
        if(phase==1){
            if(++age>550){phase=8;restore();return;}
            if(saved){
                if(++index>1){phase=8;restore();return;}
                age=0;ready=false;saved=false;s.execute(FlatTerritoryProof::move);
            }
            if(age==100)ready=true;
        }else if(phase==8&&++age>=65){
            mc.options.hideGui=hud;phase=9;mc.stop();
        }
    }
    private static void move(){
        int sign=index==0?1:-1;
        sp.teleportTo(sp.serverLevel(),8,-54,1959*sign,sign>0?24:156,8);
    }
    private static void restore(){
        age=0;ready=false;
        if(sp!=null&&old!=null)sp.server.execute(()->{sp.teleportTo(sp.serverLevel(),old.x,old.y,old.z,yaw,pitch);sp.setGameMode(mode);});
    }
    @SubscribeEvent public static void frame(RenderFrameEvent.Post ignored){
        if(!ready||saved)return;
        var mc=Minecraft.getInstance();int sign=index==0?1:-1;
        if(mc.player==null||mc.level==null||mc.screen!=null||Math.abs(mc.player.getZ()-1959*sign)>1)return;
        if(!mc.level.hasChunk(0,(1970*sign)>>4)||!mc.level.getBlockState(new BlockPos(0,-61,1970*sign)).is(Blocks.COARSE_DIRT))return;
        try(var pic=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
            var name=index==0?"01-qicheng-emerald.png":"02-mechanical-cogwheel.png";
            pic.writeToFile(Path.of(D,name));saved=true;
            System.out.println("GODONE_FLAT_TERRITORY_PROOF "+name);
        }catch(Exception ex){System.err.println("GODONE_FLAT_TERRITORY_PROOF_ERROR "+ex);}
    }
}
