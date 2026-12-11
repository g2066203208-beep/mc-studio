package dev.cloudwindow;
import net.minecraft.client.multiplayer.ClientLevel;
public interface PortalCommitClientAccess {
    void realwalkers$bindOccupiedPortalWorld(ClientLevel target);
    void realwalkers$swapPortalViewRenderer(net.minecraft.client.renderer.LevelRenderer renderer);
}
