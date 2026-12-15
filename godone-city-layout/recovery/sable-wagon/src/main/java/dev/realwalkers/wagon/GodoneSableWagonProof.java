package dev.realwalkers.wagon;

import com.mojang.logging.LogUtils;
import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Opt-in only once in the existing client; executes the player's genuine registered command, then images the actual game. */
@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT)
public final class GodoneSableWagonProof {
    private static final String D=System.getProperty("godone.sableWagonProof","");
    private static volatile int stage;
    private static int age;
    private static volatile BlockPos ground;
    private static volatile boolean viewReady;
    private static volatile java.util.UUID permittedCamera;
    static boolean allowedSpectator(ServerPlayer planned){
        return planned.isSpectator()&&planned.getUUID().equals(permittedCamera)&&stage==1;
    }
    private static boolean captured,oldHud;
    private static Vec3 old;
    private static float oldYaw,oldPitch;
    @SubscribeEvent public static void tick(ClientTickEvent.Post ignored){
        if(!D.matches("/tmp/[A-Za-z0-9._-]+")||stage==9)return;
        var mc=Minecraft.getInstance();var s=mc.getSingleplayerServer();
        if(s==null||mc.player==null||mc.level==null||mc.screen!=null)return;
        if(stage==0){
            if(!Boolean.getBoolean("godone.sableWagonPrototype")||!Files.isRegularFile(Path.of(D,"run-sable-cart.request"))||
              (!mc.player.isCreative()&&!mc.player.isSpectator())||!(s.overworld().getChunkSource().getGenerator() instanceof FlatLevelSource))return;
            if(++age<100)return;stage=1; age=0;oldHud=mc.options.hideGui;
            var uuid=mc.player.getUUID();
            s.execute(()->{
                ServerPlayer p=s.getPlayerList().getPlayer(uuid);if(p==null)return;
                var site=GodoneSableWagon.proofSite(p);
                if(site.isEmpty()){LogUtils.getLogger().warn("GODONE_SABLE_CART_QA_SAFE_BAY_NOT_FOUND");return;}
                var g=site.get();old=p.position();oldYaw=p.getYRot();oldPitch=p.getXRot();
                permittedCamera=uuid;
                var cmd="godone_sable_cart "+(Boolean.getBoolean("godone.sableWagonProof.bodyOnly")?"body ":"build ")+g.getX()+" "+g.getY()+" "+g.getZ();
                try{s.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2),cmd);}
                finally{permittedCamera=null;}
                ground=g;
            });
            return;
        }
        if(stage==1){
            if(++age>=210&&ground==null){stage=9;mc.stop();return;}
            if(age<150||ground==null)return;
            stage=2;age=0;mc.options.hideGui=true;
            var uuid=mc.player.getUUID();var g=ground;
            s.execute(()->{
                ServerPlayer p=s.getPlayerList().getPlayer(uuid);if(p==null)return;
                double dx=6.2,dz=-6.8,dy=3.75;
                // Move only the spectator camera/player, never the Sable frame or cogs.
                p.teleportTo(p.serverLevel(),g.getX()+.5+dx,g.getY()+1+dy,g.getZ()+.5+dz,
                    (float)Math.toDegrees(Math.atan2(dx,-dz)),(float)Math.toDegrees(Math.atan2(dy-.2,Math.hypot(dx,dz))));
                viewReady=true;
            });
            return;
        }
        if(stage==2&&++age>=140){
            var uuid=mc.player.getUUID();stage=3;age=0;
            s.execute(()->{var p=s.getPlayerList().getPlayer(uuid);if(p!=null&&old!=null)p.teleportTo(p.serverLevel(),old.x,old.y,old.z,oldYaw,oldPitch);GodoneSableWagon.cleanupForProof(s);});
        }
        if(stage==3&&++age>=80){stage=9;mc.options.hideGui=oldHud;mc.stop();}
    }
    @SubscribeEvent public static void frame(RenderFrameEvent.Post ignored){
        if(stage!=2||age<45||captured||!viewReady)return;
        var mc=Minecraft.getInstance();
        try(var screenshot=Screenshot.takeScreenshot(mc.getMainRenderTarget())){
            screenshot.writeToFile(Path.of(D,"actual-sable-wagon.png"));captured=true;
            LogUtils.getLogger().info("GODONE_SABLE_CART_QA_NATIVE_CAPTURE {}",D);
        }catch(Exception ex){captured=true;LogUtils.getLogger().warn("GODONE_SABLE_CART_QA_CAPTURE_FAILED",ex);}
    }
}
