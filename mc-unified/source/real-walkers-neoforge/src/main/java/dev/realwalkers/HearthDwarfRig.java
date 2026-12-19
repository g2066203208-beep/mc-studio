package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/** One beard accessory on the native humanoid head. Body, skin and animation are untouched. */
final class HearthDwarfRig {
    private static final RenderType MATERIAL=RenderType.entityCutoutNoCull(
        ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/lineage/pigment.png"));
    private static final int DARK_HAIR=0x594037, HAIR=0x8e583d, BRASS=0xc69854;
    private static final ModelPart KIT=parts();
    private HearthDwarfRig(){}

    private static ModelPart parts(){
        var mesh=new MeshDefinition();var r=mesh.getRoot();
        box(r,"beardTop",-2.78f,-.95f,-.50f,5.56f,1.89f,1.28f);
        box(r,"beardMid",-2.17f,.71f,-.60f,4.34f,1.47f,1.30f);
        box(r,"beardLow",-1.31f,1.91f,-.47f,2.62f,1.10f,1.12f);
        box(r,"braid",-.44f,-.12f,-.42f,.88f,2.33f,.87f);
        box(r,"tie",-.50f,1.71f,-.48f,1.00f,.42f,1.00f);
        return LayerDefinition.create(mesh,32,32).bakeRoot();
    }
    private static void box(PartDefinition r,String n,float x,float y,float z,float w,float h,float d){
        r.addOrReplaceChild(n,CubeListBuilder.create().texOffs(0,0).addBox(x,y,z,w,h,d),PartPose.ZERO);
    }

    static void render(HumanoidModel<?> m,LivingEntity actor,PoseStack ps,MultiBufferSource buffers,
                       int light,float age,float stride,float amount){
        var v=buffers.getBuffer(MATERIAL);
        if(!m.head.visible || !actor.getItemBySlot(EquipmentSlot.HEAD).isEmpty())return;
        ps.pushPose();m.head.translateAndRotate(ps);ps.translate(0,-.48/16,-4.45/16);
        draw(ps,v,light,"beardTop",DARK_HAIR);draw(ps,v,light,"beardMid",HAIR);
        draw(ps,v,light,"beardLow",DARK_HAIR);
        float step=Mth.clamp(amount*2.5f,0,1);
        for(int side:new int[]{-1,1}){
            ps.pushPose();ps.translate(side*1.51/16,.94/16,-.70/16);
            ps.mulPose(Axis.ZP.rotationDegrees(side*(11+2*Mth.sin(age*.13f+side))));
            ps.mulPose(Axis.XP.rotationDegrees(8+step*9*Mth.sin(stride*.71f-side*.29f)));
            draw(ps,v,light,"braid",HAIR);draw(ps,v,light,"tie",BRASS);ps.popPose();
        }
        ps.popPose();
    }

    private static void draw(PoseStack ps,VertexConsumer v,int light,String key,int rgb){
        KIT.getChild(key).render(ps,v,light,OverlayTexture.NO_OVERLAY,0xff000000|rgb);
    }
}
