package dev.cloudwindow;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/** Diagnostic only: separate a real skin identity change from the local avatar not being drawn. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
public final class PortalAvatarWitness {
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("portal_avatar_qa");
    private static Pending pending;
    private record Look(ResourceLocation texture,PlayerSkin.Model model,ResourceLocation cape,
                        ResourceLocation elytra,int layers,boolean invisible) {}
    private static final class Pending {
        final LocalPlayer player;
        final Look before;
        final ResourceLocation source;
        final long started=System.nanoTime();
        int destinationFrames;
        boolean rendered;
        Pending(LocalPlayer player){
            this.player=player;
            this.before=look(player);
            this.source=player.level().dimension().location();
        }
    }

    private static Look look(LocalPlayer p) {
        var skin=p.getSkin();
        int layers=0;
        for(var part:net.minecraft.world.entity.player.PlayerModelPart.values())
            if(p.isModelPartShown(part))layers|=part.getMask();
        return new Look(skin.texture(),skin.model(),skin.capeTexture(),skin.elytraTexture(),layers,p.isInvisible());
    }
    static void before(LocalPlayer player){
        if(SplitAxisFlightQa.SIX_FACES)pending=new Pending(player);
    }
    static void after(LocalPlayer player,boolean committed){
        var sample=pending;
        if(sample==null||sample.player!=player)return;
        if(!committed){pending=null;return;}
        var now=look(player);
        LOG.info("PORTAL_AVATAR_COMMIT source={} target={} sameAppearance={} before={} after={}",
            sample.source,player.level().dimension().location(),sample.before.equals(now),sample.before,now);
    }
    @SubscribeEvent public static void draw(RenderPlayerEvent.Post event){
        var sample=pending;
        if(sample==null||sample.player!=event.getEntity()||PortalDestinationIris.inDestinationPass())return;
        var mc=Minecraft.getInstance();
        if(mc.level!=sample.player.level()||sample.source.equals(mc.level.dimension().location()))return;
        sample.rendered=true;
    }
    @SubscribeEvent public static void frame(RenderLevelStageEvent event){
        var sample=pending;
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES||sample==null||
           PortalDestinationIris.inDestinationPass())return;
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player!=sample.player||System.nanoTime()-sample.started>30_000_000_000L){pending=null;return;}
        if(mc.level!=sample.player.level()||sample.source.equals(mc.level.dimension().location()))return;
        sample.destinationFrames++;
        var current=look(sample.player);
        if(sample.destinationFrames<=5||sample.destinationFrames%10==0){
            var camera=event.getCamera().getPosition();
            var distance=camera.distanceTo(sample.player.getEyePosition());
            LOG.info("PORTAL_AVATAR_FRAME frame={} drawn={} thirdPerson={} cameraDistance={} sameAppearance={} current={}",
                sample.destinationFrames,sample.rendered,!mc.options.getCameraType().isFirstPerson(),distance,
                sample.before.equals(current),current);
        }
        sample.rendered=false;
        if(sample.destinationFrames>=30)pending=null;
    }
    private PortalAvatarWitness(){}
}
