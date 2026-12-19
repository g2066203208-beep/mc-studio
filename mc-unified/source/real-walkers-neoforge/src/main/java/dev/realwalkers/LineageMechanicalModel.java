package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/** The mechanical lineage is a core badge and two temple sockets on native Steve pivots. */
final class LineageMechanicalModel {
    private static final RenderType METAL=RenderType.entityCutoutNoCull(
        ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/lineage/pigment.png"));
    private static final ModelPart PARTS=bake();

    private LineageMechanicalModel(){}
    private static ModelPart bake(){
        var mesh=new MeshDefinition();var p=mesh.getRoot();
        p.addOrReplaceChild("frame",CubeListBuilder.create().texOffs(0,0)
            .addBox(-1.78f,-1.72f,-.56f,3.56f,3.44f,.69f),PartPose.ZERO);
        p.addOrReplaceChild("cradle",CubeListBuilder.create().texOffs(0,0)
            .addBox(-1.18f,-1.10f,-.71f,2.36f,2.2f,.38f),PartPose.ZERO);
        p.addOrReplaceChild("core",CubeListBuilder.create().texOffs(0,0)
            .addBox(-.61f,-.62f,-.88f,1.22f,1.24f,.29f),PartPose.ZERO);
        p.addOrReplaceChild("socket",CubeListBuilder.create().texOffs(0,0)
            .addBox(-.37f,-.92f,-.81f,.74f,1.84f,1.62f),PartPose.ZERO);
        return LayerDefinition.create(mesh,32,32).bakeRoot();
    }
    static void render(HumanoidModel<?> model,LivingEntity actor,PoseStack ps,MultiBufferSource buffers,int light,float age){
        var v=buffers.getBuffer(METAL);
        if(model.body.visible&&actor.getItemBySlot(EquipmentSlot.CHEST).isEmpty()){
            ps.pushPose();model.body.translateAndRotate(ps);ps.translate(0,4.9/16,-2.31/16);
            part(ps,v,light,0xff947352,"frame");part(ps,v,light,0xff283136,"cradle");
            int mint=200+(int)(22*Mth.sin(age*.12f));
            part(ps,v,LightTexture.FULL_BRIGHT,0xff3600a3|(mint<<8),"core");ps.popPose();
        }
        if(model.head.visible&&actor.getItemBySlot(EquipmentSlot.HEAD).isEmpty()){
            for(int side=-1;side<=1;side+=2){
                ps.pushPose();model.head.translateAndRotate(ps);ps.translate(side*4.47/16,-4.1/16,0);
                part(ps,v,light,0xff6e6c63,"socket");ps.popPose();
            }
        }
    }

    private static void part(PoseStack ps,VertexConsumer v,int light,int color,String name){
        PARTS.getChild(name).render(ps,v,light,OverlayTexture.NO_OVERLAY,color);
    }
}
