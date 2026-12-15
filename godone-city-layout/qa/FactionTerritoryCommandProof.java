package dev.aeroprobe;
import dev.realwalkers.city.*;
import java.nio.file.*;
import net.minecraft.client.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
public final class FactionTerritoryCommandProof {
    private static final String D=System.getProperty("godone.factionClaims.proof.dir","");
    private static final String CARROT="qa_carrot", POTATO="qa_potato";
    private static ServerPlayer driver;
    private static Vec3 old;
    private static GameType mode;
    private static float yaw,pitch;
    private static boolean begun,hud,ready,saved;
    private static volatile boolean setup,done,failed;
    private static volatile int desired;
    private static int age,finishedAge;
    private static String preStatus="";
    @SubscribeEvent public static void tick(ClientTickEvent.Post ignored){
        if(!D.matches("/tmp/[A-Za-z0-9._-]+"))return;
        var mc=Minecraft.getInstance();var server=mc.getSingleplayerServer();
        if(server==null||mc.player==null||mc.level==null)return;
        if(done||failed){
            if(++finishedAge==45){mc.options.hideGui=hud;mc.stop();}return;
        }
        if(!begun){
            if(!CityStartupAdapter.isCanonicalWorld(server)||!Files.isRegularFile(Path.of(D,"faction-claim-proof.request"))||
                !"qicheng".equals(FactionTerritoryRuntime.ownerAt(server,0,1975))||
                !"mechanical".equals(FactionTerritoryRuntime.ownerAt(server,0,-1975)))return;
            begun=true;hud=mc.options.hideGui;mc.options.hideGui=true;
            var id=mc.player.getUUID();
            server.execute(()->{
                driver=server.getPlayerList().getPlayer(id);if(driver==null){failed=true;return;}
                old=driver.position();yaw=driver.getYRot();pitch=driver.getXRot();mode=driver.gameMode.getGameModeForPlayer();
                try{
                    if(FactionTerritoryRuntime.ownerAt(server,96,96)!=null||FactionTerritoryRuntime.ownerAt(server,192,96)!=null||
                        FactionTerritoryRuntime.ownerAt(server,128,96)!=null)throw new IllegalStateException("Demo territory not empty");
                    command("claim "+CARROT+" 6 6 7 7 minecraft:carrot");
                    command("claim "+CARROT+" 8 6 8 7 minecraft:carrot");
                    if(!CARROT.equals(FactionTerritoryRuntime.ownerAt(server,128,96)))throw new IllegalStateException("Extension not owned");
                    command("revoke "+CARROT+" 8 6 8 7");
                    if(FactionTerritoryRuntime.ownerAt(server,128,96)!=null)throw new IllegalStateException("Revoked extension still owned");
                    command("claim "+POTATO+" 12 6 13 7 minecraft:potato");
                    if(!CARROT.equals(FactionTerritoryRuntime.ownerAt(server,96,96))||!POTATO.equals(FactionTerritoryRuntime.ownerAt(server,192,96)))
                        throw new IllegalStateException("Native command did not publish both claims");
                    driver.setGameMode(GameType.SPECTATOR);move(0);setup=true;
                }catch(Exception e){cleanup(e);}
            });
            return;
        }
        if(!setup)return;
        if(++age>500){server.execute(()->cleanup(new IllegalStateException("Native claim screenshot timed out")));setup=false;return;}
        if(saved){
            if(desired==0){age=0;ready=false;saved=false;desired=1;server.execute(()->move(1));}
            else {setup=false;server.execute(()->cleanup(null));}
        }else if(age>=110)ready=true;
    }
    private static void move(int step){
        driver.teleportTo(driver.serverLevel(),step==0?109:205,-54,88,8,2);
    }
    private static void command(String arg){
        driver.server.getCommands().performPrefixedCommand(driver.createCommandSourceStack().withPermission(2),"godoneclaim "+arg);
    }
    private static void cleanup(Exception failure){
        try{
            var src=driver.createCommandSourceStack().withPermission(2);
            var s=driver.server;
            if(CARROT.equals(FactionTerritoryRuntime.ownerAt(s,96,96)))command("revoke "+CARROT+" 6 6 8 7");
            if(POTATO.equals(FactionTerritoryRuntime.ownerAt(s,192,96)))command("revoke "+POTATO+" 12 6 13 7");
            FactionTerritoryRuntime.unregisterEmpty(src,CARROT);FactionTerritoryRuntime.unregisterEmpty(src,POTATO);
            if(FactionTerritoryRuntime.ownerAt(s,96,96)!=null||FactionTerritoryRuntime.ownerAt(s,192,96)!=null||
               !"qicheng".equals(FactionTerritoryRuntime.ownerAt(s,0,1975))||!"mechanical".equals(FactionTerritoryRuntime.ownerAt(s,0,-1975)))
                throw new IllegalStateException("Cleanup/real claims validation failed");
            if(failure!=null)throw failure;
            Files.writeString(Path.of(D,"faction-command-proof.tsv"),
                "claim\tcarrot\tpotato\nextend\t2 chunks\trevoked\ncleanup\tall demo claims removed\t2 real territories preserved\n");
            System.out.println("GODONE_FACTION_COMMAND_PROOF_COMPLETE actual_cmds=true extension_revoke=true cleanup=true");
        }catch(Exception e){failed=true;System.err.println("GODONE_FACTION_COMMAND_PROOF_FAILED "+e);}
        finally{
            driver.teleportTo(driver.serverLevel(),old.x,old.y,old.z,yaw,pitch);driver.setGameMode(mode);done=true;
        }
    }
    @SubscribeEvent public static void frame(RenderFrameEvent.Post ignored){
        if(!ready||saved||done||failed)return;
        var mc=Minecraft.getInstance();int step=desired;
        if(mc.level==null||mc.player==null||mc.screen!=null||Math.abs(mc.player.getX()-(step==0?109:205))>1)return;
        int x=step==0?6:12;
        if(!mc.level.hasChunk(x,6)||!mc.level.hasChunk(x+1,6))return;
        try(var pic=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
            pic.writeToFile(Path.of(D,step==0?"01-carrot.png":"02-potato.png"));saved=true;
        }catch(Exception e){System.err.println("GODONE_FACTION_COMMAND_FRAME_FAILED "+e);}
    }
}
