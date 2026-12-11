package dev.cloudwindow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.LoggerFactory;

/** Only in a new, disposable source QA client; uses the game's normal fresh-world creation path. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class HeavenWorldBootQa {
    private static final boolean ENABLED=Boolean.getBoolean("nativecloud.heavenWorldBootQa");
    private static final org.slf4j.Logger LOG=LoggerFactory.getLogger("heaven_world_boot_qa");
    private static int phase;
    private static Object seen;
    private static String readyDimension="";
    private static final String FLAG=System.getProperty("nativecloud.heavenCaptureReady","");
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!ENABLED)return;
        var mc=Minecraft.getInstance();
        if(!FLAG.isEmpty()&&mc.level!=null&&mc.player!=null&&mc.screen==null){
            var dim=mc.level.dimension().location().toString();
            if(!dim.equals(readyDimension)){
                try{
                    java.nio.file.Files.writeString(java.nio.file.Path.of(FLAG+".client-dimension"),dim);
                    readyDimension=dim;
                    LOG.info("HEAVEN_CAPTURE_CLIENT_READY {}",dim);
                }catch(java.io.IOException ex){LOG.error("HEAVEN_CAPTURE_CLIENT_READY_FAILED",ex);}
            }
        }
        if(phase>=3)return;
        if(mc.level!=null&&mc.player!=null){
            if(mc.screen==null){
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                phase=3;
                LOG.info("HEAVEN_CAPTURE_CAMERA third-person rear");
            }
            return;
        }
        var screen=mc.screen;
        if(screen==null)return;
        if(screen!=seen){seen=screen;LOG.info("HEAVEN_QA_SCREEN {} title={}",screen.getClass().getName(),screen.getTitle().getString());}
        if(phase==2&&screen instanceof ConfirmScreen && screen.getTitle().getString().toLowerCase(java.util.Locale.ROOT).contains("experimental")){
            for(var child:screen.children()){
                if(child instanceof Button b&&b.active&&b.visible&&b.getMessage().getContents() instanceof TranslatableContents t&&t.getKey().equals("gui.yes")){
                    LOG.info("HEAVEN_QA_ACCEPT_EXPERIMENTAL disposable world only");
                    b.onPress();return;
                }
            }
        }
        if(phase==0&&screen instanceof TitleScreen){
            phase=1;
            LOG.info("HEAVEN_QA_OPEN_FRESH");
            CreateWorldScreen.openFresh(mc,screen);
        }else if(phase==1&&screen instanceof CreateWorldScreen create){
            var state=create.getUiState();
            state.setName("SourceHeavenStressQA");
            state.setSeed("617104");
            state.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            state.setAllowCommands(true);
            for(var child:create.children()){
                if(child instanceof Button b&&b.active&&b.visible
                    &&b.getMessage().getContents() instanceof TranslatableContents t
                    &&(t.getKey().equals("selectWorld.create")||t.getKey().equals("selectWorld.createNew"))){
                    phase=2;
                    LOG.info("HEAVEN_QA_CREATE_WORLD name={} commands={}",state.getName(),state.isAllowCommands());
                    b.onPress();return;
                }
            }
            // Private Mojang-mapped method in the source-only dev client; no normal gameplay hook.
            try{
                var method=CreateWorldScreen.class.getDeclaredMethod("onCreate");
                method.setAccessible(true);phase=2;
                LOG.info("HEAVEN_QA_CREATE_WORLD name={} commands={} viaNativeCreate",state.getName(),state.isAllowCommands());
                method.invoke(create);
            }catch(ReflectiveOperationException ex){
                phase=3;LOG.error("HEAVEN_QA_CREATE_FAILED",ex);
            }
        }
    }
    private HeavenWorldBootQa(){}
}
