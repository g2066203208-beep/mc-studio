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
    private static EntityModelSet owner;
    private static NightmareModel<AbstractClientPlayer> wide,slim;
    public static boolean draw(AbstractClientPlayer p,PlayerModel<?> vanilla,PoseStack pose,MultiBufferSource buffers,int light,int overlay,float partial){
        if(p instanceof WalkerPlayerView||!PlayerNightmareState.active(p)||p.isInvisible()||p.isSpectator())return false;
        var current=Minecraft.getInstance().getEntityModels();
        if(owner!=current){owner=current;wide=null;slim=null;}
        var skin=p.getSkin();boolean thin=skin.model()==PlayerSkin.Model.SLIM;
        if(thin&&slim==null)slim=new NightmareModel<>(owner.bakeLayer(ModelLayers.PLAYER_SLIM),true);
        if(!thin&&wide==null)wide=new NightmareModel<>(owner.bakeLayer(ModelLayers.PLAYER),false);
        var dest=thin?slim:wide;
        dest.sample(p,p.walkAnimation.speed(partial),p.tickCount+partial);
        dest.readFinalPose(vanilla);
        dest.renderToBuffer(pose,buffers.getBuffer(RenderType.entityTranslucentCull(skin.texture())),light,overlay,-1);
        dest.shadows(pose,buffers,light);
        return true;
    }
}
