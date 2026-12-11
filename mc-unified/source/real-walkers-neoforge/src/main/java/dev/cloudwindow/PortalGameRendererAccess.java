package dev.cloudwindow;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LightTexture;

public interface PortalGameRendererAccess {
    Camera realwalkers$portalCameraField();
    LightTexture realwalkers$portalLightField();
    boolean realwalkers$portalHandFlag();
    void realwalkers$bindPortalRenderFields(Camera camera,LightTexture light,boolean hand);
}
