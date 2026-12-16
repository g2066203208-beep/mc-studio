package dev.realwalkers;

import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;

/** An intentional click on the rendered prayer ward in the integrated world. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class RoadPrayerWardClick {
    private RoadPrayerWardClick(){}
    @SubscribeEvent
    public static void use(InputEvent.InteractionKeyMappingTriggered event){
        if(!event.isUseItem()||event.getHand()!=InteractionHand.MAIN_HAND||event.isCanceled())return;
        var mc=Minecraft.getInstance();var p=mc.player;var server=mc.getSingleplayerServer();
        if(mc.screen!=null||p==null||mc.level==null||server==null||p.isSpectator())return;
        var eye=p.getEyePosition();var dir=p.getLookAngle();
        double cap=Math.min(4.5,p.blockInteractionRange());
        if(mc.hitResult!=null&&mc.hitResult.getType()!=HitResult.Type.MISS)
            cap=Math.min(cap,eye.distanceTo(mc.hitResult.getLocation())-.001);
        for(var w:RoadPrayerWard.walls(server,mc.level.dimension().location())){
            if(RoadPrayerWard.rayWall(eye,dir,w.edge(),w.floorY())>cap)continue;
            event.setCanceled(true);event.setSwingHand(false);
            var id=p.getUUID();
            server.execute(()->{
                var actor=server.getPlayerList().getPlayer(id);
                if(actor!=null&&RoadPrayerWard.requestClickedWard(actor))actor.swing(InteractionHand.MAIN_HAND,true);
            });
            return;
        }
    }
}
