package dev.cloudwindow;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class SableApertureRenderEvents {
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void reset(RenderFrameEvent.Pre event){SableApertureRenderStaging.reset();}
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void fallback(RenderLevelStageEvent event){
        if(event.getStage()==RenderLevelStageEvent.Stage.AFTER_LEVEL)SableApertureRenderStaging.finish(event);
    }
}
