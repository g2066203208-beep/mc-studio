package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/** One beard accessory on the native humanoid head. Body, skin and animation are untouched. */
final class HearthDwarfRig {
    private static final RenderType MATERIAL=RenderType.entityCutoutNoCull(
        ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/lineage/pigment.png"));
    private static final int BEARD_COLOR=0xff69422f;
    private static final ModelPart KIT=parts();
    private HearthDwarfRig(){}

    private static ModelPart parts(){
        var mesh=new MeshDefinition();
        // One head-bound piece: pixel steps share exact edges, with no detached braids.
        mesh.getRoot().addOrReplaceChild("beard",CubeListBuilder.create().texOffs(0,0)
            .addBox(-3,-1.25f,-.5f,6,1.25f,.94f)
            .addBox(-2.5f,0,-.5f,5,1,.94f)
            .addBox(-2,1,-.5f,4,1,.94f)
            .addBox(-1.5f,2,-.5f,3,1,.94f)
            .addBox(-1,3,-.5f,2,.72f,.94f),
            PartPose.ZERO);
        return LayerDefinition.create(mesh,32,32).bakeRoot().getChild("beard");
    }

    static void render(HumanoidModel<?> m,LivingEntity actor,PoseStack ps,MultiBufferSource buffers,
                       int light,float age,float stride,float amount){
        if(!m.head.visible || !actor.getItemBySlot(EquipmentSlot.HEAD).isEmpty())return;
        ps.pushPose();
        m.head.translateAndRotate(ps);
        ps.translate(0,-.40/16,-4.53/16);
        KIT.render(ps,buffers.getBuffer(MATERIAL),light,OverlayTexture.NO_OVERLAY,BEARD_COLOR);
        ps.popPose();
    }
}
