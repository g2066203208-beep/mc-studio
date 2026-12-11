package dev.cloudwindow;

import dev.realwalkers.mixin.SplitAxisCreateWorldAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class SplitAxisBootstrap {
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("portal_x0_bootstrap");
    private static boolean requested,submitted;
    private static CameraType previousCamera;
    private SplitAxisBootstrap(){}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!SplitAxisFlightQa.ENABLED)return;
        var mc=Minecraft.getInstance();
        if(SplitAxisFlightQa.client!=null&&previousCamera==null){
            previousCamera=mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }else if(SplitAxisFlightQa.client==null&&previousCamera!=null){
            mc.options.setCameraType(previousCamera);
            previousCamera=null;
        }
        if(!Boolean.getBoolean("nativecloud.createFreshAxisSaveQa"))return;
        if(mc.screen instanceof TitleScreen title&&!requested){
            if(mc.getLevelSource().levelExists(SplitAxisFlightQa.WORLD_NAME)){
                requested=true;
                LOG.warn("X0_AXIS_BOOTSTRAP refused to overwrite existing save");
                return;
            }
            requested=true;
            CreateWorldScreen.openFresh(mc,title);
        }else if(requested&&!submitted&&mc.screen instanceof CreateWorldScreen create){
            submitted=true;
            create.getUiState().setName(SplitAxisFlightQa.WORLD_NAME);
            create.getUiState().setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
            create.getUiState().setAllowCommands(true);
            ((SplitAxisCreateWorldAccess)create).realwalkers$createSplitSave();
            LOG.info("X0_AXIS_BOOTSTRAP started native fresh-world creation");
        }
    }
}
