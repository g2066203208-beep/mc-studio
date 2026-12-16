package dev.realwalkers;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;

/** Keeps stock leg/head animation and skin while both hands stay close to the torso. */
final class RestraintRenderer extends MobRenderer<Walker, PlayerModel<Walker>> {
    RestraintRenderer(Context context, boolean slim) {
        super(context, new PlayerModel<Walker>(context.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim) {
            @Override public void setupAnim(Walker npc, float walk, float stride, float age, float yaw, float pitch) {
                super.setupAnim(npc, walk, stride, age, yaw, pitch);
                rightArm.xRot = -.58F;
                leftArm.xRot = -.58F;
                rightArm.yRot = -.13F;
                leftArm.yRot = .13F;
                rightArm.zRot = -.53F;
                leftArm.zRot = .53F;
                rightSleeve.copyFrom(rightArm);
                leftSleeve.copyFrom(leftArm);
            }
        }, .45F);
        addLayer(new HumanoidArmorLayer<>(this,
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
                new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)), context.getModelManager()));
        addLayer(new AngelWingsLayer(this));
        addLayer(new UndeadGuardLayer(this));
        addLayer(new WhiteTowerArmorLayer<>(this));
    }

    @Override public ResourceLocation getTextureLocation(Walker npc) {
        return WalkerPlayerView.walkerSkin(npc).texture();
    }
}
