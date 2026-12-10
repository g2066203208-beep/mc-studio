package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.PlayerSkin;

/** Replace only the already-posed skin draw, never replace PlayerRenderer or its item/armor layers. */
public final class PlayerNightmareRender {
    private static final boolean TOUCH=net.neoforged.fml.ModList.get().isLoaded("touch_n_motion");
    private static EntityModelSet owner;
    private static NightmareModel<AbstractClientPlayer> wide,slim;
    public static boolean draw(AbstractClientPlayer p,PlayerModel<?> vanilla,PoseStack pose,MultiBufferSource buffers,int light,int overlay,float partial){
        if(p instanceof WalkerPlayerView||p.isInvisible()||p.isSpectator())return false;
        int form=PlayerNightmareState.rank(p);
        if(form==5){
            if(TOUCH)TouchLegs.ferryman(p,vanilla);
            vanilla.renderToBuffer(pose,buffers.getBuffer(RenderType.entityTranslucentCull(p.getSkin().texture())),light,overlay,0xC6C9DCE3);
            FerrymanLayer.render(pose,buffers,vanilla,p,light,p.tickCount+partial);
            return true;
        }
        if(form==6){
            if(TOUCH)TouchLegs.ferryman(p,vanilla);
            vanilla.renderToBuffer(pose,buffers.getBuffer(RenderType.entityTranslucentCull(p.getSkin().texture())),light,overlay,0x824B4A60);
            ReaperFog.render(pose,buffers,vanilla,p,light,p.tickCount+partial);
            return true;
        }
        if(form!=4)return false;
        var current=Minecraft.getInstance().getEntityModels();
        if(owner!=current){owner=current;wide=null;slim=null;}
        var skin=p.getSkin();boolean thin=skin.model()==PlayerSkin.Model.SLIM;
        if(thin&&slim==null)slim=new NightmareModel<>(owner.bakeLayer(ModelLayers.PLAYER_SLIM),true);
        if(!thin&&wide==null)wide=new NightmareModel<>(owner.bakeLayer(ModelLayers.PLAYER),false);
        var dest=thin?slim:wide;
        dest.sample(p,p.walkAnimation.speed(partial),p.tickCount+partial);
        dest.readFinalPose(vanilla);
        if(TOUCH)TouchLegs.apply(p,vanilla,dest);
        dest.renderToBuffer(pose,buffers.getBuffer(RenderType.entityTranslucentCull(skin.texture())),light,overlay,-1);
        dest.shadows(pose,buffers,light);
        return true;
    }
    private static final class TouchLegs {
        private static final boolean TRACE=Boolean.getBoolean("realwalkers.traceNightmareMotion");
        private static int lastTick=Integer.MIN_VALUE;
        private static java.util.function.Function<String,net.minecraft.client.model.geom.ModelPart> playerBones(PlayerModel<?> source){
            return key->switch(key){
                case "head"->source.head;case "body"->source.body;
                case "left_arm"->source.leftArm;case "right_arm"->source.rightArm;
                case "left_leg"->source.leftLeg;case "right_leg"->source.rightLeg;
                default->null;
            };
        }
        static void ferryman(AbstractClientPlayer p,PlayerModel<?> model){
            if(traben.entity_model_features.EMFAnimationApi.isModelAnimatedByEMF(model))return;
            var m=playerBones(model);
            strm.touchnmotion.footgrounding.compat.FootGrounding.recordAnimated(p.getUUID(),m);
            var before=model.rightLeg.y;
            var leftBefore=model.leftLeg.y;
            long t=TRACE?System.nanoTime():0;
            strm.touchnmotion.footgrounding.compat.FootGrounding.apply(p.getUUID(),m);
            if(TRACE&&lastTick!=p.tickCount&&p.tickCount%8==0){
                lastTick=p.tickCount;
                com.mojang.logging.LogUtils.getLogger().info("Real Walkers Touch cloth: tick={} right={} left={} applyMicros={} subtleOnly=true",
                 p.tickCount,model.rightLeg.y-before,model.leftLeg.y-leftBefore,(System.nanoTime()-t)/1000);
            }
            model.jacket.copyFrom(model.body);
            model.leftSleeve.copyFrom(model.leftArm);model.rightSleeve.copyFrom(model.rightArm);
            model.leftPants.copyFrom(model.leftLeg);model.rightPants.copyFrom(model.rightLeg);
        }
        static void apply(AbstractClientPlayer p,PlayerModel<?> source,NightmareModel<?> dst){
            // EMF already applies Touch's offsets to its animated models. For a plain/custom
            // replacement skipped by EMF, consume the stored per-player solver output once.
            if(traben.entity_model_features.EMFAnimationApi.isModelAnimatedByEMF(source))return;
            var parts=dst.touchParts();
            strm.touchnmotion.footgrounding.compat.FootGrounding.recordAnimated(p.getUUID(),parts);
            float beforeX=dst.rightLeg.xRot,beforeY=dst.rightLeg.y;
            strm.touchnmotion.footgrounding.compat.FootGrounding.apply(p.getUUID(),parts);
            if(TRACE&&p.tickCount!=lastTick&&p.tickCount%10==0){
                lastTick=p.tickCount;
                com.mojang.logging.LogUtils.getLogger().info("Nightmare Touch: tick={} rightLegYDelta={} rightLegXRotDelta={}",
                  p.tickCount,dst.rightLeg.y-beforeY,dst.rightLeg.xRot-beforeX);
            }
        }
    }
}
