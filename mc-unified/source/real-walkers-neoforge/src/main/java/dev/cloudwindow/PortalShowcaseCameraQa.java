package dev.cloudwindow;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;

/** Isolated video fixture: third-person follow camera with vanilla obstacle clipping. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class PortalShowcaseCameraQa {
    private static final boolean ENABLED=Boolean.getBoolean("nativecloud.portalShowcaseCameraQa");
    private static boolean reported;
    @SubscribeEvent public static void distance(CalculateDetachedCameraDistanceEvent event){
        var mc=Minecraft.getInstance();
        if(!ENABLED || mc.player==null || event.isCameraFlipped() || event.getCamera().getEntity()!=mc.player)return;
        event.setDistance(23);
        if(!reported){
            reported=true;
            org.slf4j.LoggerFactory.getLogger("portal_showcase_camera_qa").info("PORTAL_SHOWCASE_CAMERA rear third person, requestedDistance=23, nativeCollision=true");
        }
    }
    private PortalShowcaseCameraQa(){}
}
