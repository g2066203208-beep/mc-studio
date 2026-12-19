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

/** Original Ironhearth silhouette. Shells bind to animated limbs and yield to worn armor. */
final class HearthDwarfRig {
    private static final RenderType MATERIAL=RenderType.entityCutoutNoCull(
        ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/lineage/pigment.png"));
    private static final int WOOL=0x34544e, LIGHT_WOOL=0x49726a, LEATHER=0x412e27, RIM=0x674533,
        BRASS=0xc69854, DARK_HAIR=0x594037, HAIR=0x8e583d, SOLE=0x30282a;
    private static final ModelPart KIT=parts();
    private HearthDwarfRig(){}

    private static ModelPart parts(){
        var mesh=new MeshDefinition();var r=mesh.getRoot();
        box(r,"jacket",-4.53f,.02f,-2.41f,9.06f,11.98f,4.83f);
        box(r,"yoke",-4.66f,-.14f,-2.54f,9.32f,3.22f,5.08f);
        box(r,"lapel",-.55f,2.75f,-2.51f,1.10f,6.2f,.12f);
        box(r,"belt",-4.64f,8.5f,-2.55f,9.28f,1.83f,5.10f);
        box(r,"buckle",-1.08f,8.66f,-2.77f,2.16f,1.49f,.28f);
        box(r,"buckleInset",-.64f,8.94f,-2.83f,1.28f,.92f,.12f);
        box(r,"backSeam",-.29f,3.07f,2.40f,.58f,5.43f,.13f);
        box(r,"sleeve",-2.46f,-2.20f,-2.32f,4.93f,8.22f,4.64f);
        box(r,"cuff",-2.52f,5.37f,-2.38f,5.04f,1.25f,4.76f);
        box(r,"shoulder",-2.62f,-2.44f,-2.43f,5.24f,2.62f,4.86f);
        box(r,"trouser",-2.25f,-.48f,-2.29f,4.50f,12.36f,4.57f);
        box(r,"boot",-2.23f,7.77f,-2.72f,4.46f,4.20f,5.09f);
        box(r,"welt",-2.29f,11.18f,-2.80f,4.58f,.82f,5.20f);
        box(r,"toe",-2.08f,10.34f,-2.99f,4.16f,.93f,.34f);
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
        if(actor.getItemBySlot(EquipmentSlot.CHEST).isEmpty()){
            ps.pushPose();m.body.translateAndRotate(ps);
            draw(ps,v,light,"jacket",WOOL);draw(ps,v,light,"yoke",LIGHT_WOOL);
            draw(ps,v,light,"lapel",LIGHT_WOOL);draw(ps,v,light,"backSeam",0x6d8571);
            draw(ps,v,light,"belt",LEATHER);draw(ps,v,light,"buckle",BRASS);draw(ps,v,light,"buckleInset",RIM);
            ps.popPose();
            for(int side:new int[]{-1,1}){
                ps.pushPose();(side<0?m.rightArm:m.leftArm).translateAndRotate(ps);
                ps.translate(side*1.12/16,0,0);
                draw(ps,v,light,"sleeve",WOOL);draw(ps,v,light,"cuff",RIM);
                draw(ps,v,light,"shoulder",LIGHT_WOOL);ps.popPose();
            }
        }
        for(int side:new int[]{-1,1}){
            ps.pushPose();(side<0?m.rightLeg:m.leftLeg).translateAndRotate(ps);
            if(actor.getItemBySlot(EquipmentSlot.LEGS).isEmpty()){
                ps.pushPose();
                // Native thighs overlap slightly at rest. Nest one dark fabric shell
                // inside the other rather than leave a blue stripe or coplanar faces.
                if(side>0)ps.scale(.995f,.999f,.984f);
                draw(ps,v,light,"trouser",LEATHER);ps.popPose();
            }
            ps.translate(side*.43/16,0,0);
            if(actor.getItemBySlot(EquipmentSlot.FEET).isEmpty()){
                draw(ps,v,light,"boot",RIM);draw(ps,v,light,"welt",SOLE);draw(ps,v,light,"toe",LEATHER);
            }
            ps.popPose();
        }
        // Keep the skin's eyes and mouth; no static sculpted face painted over them.
        if(!actor.getItemBySlot(EquipmentSlot.HEAD).isEmpty())return;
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
