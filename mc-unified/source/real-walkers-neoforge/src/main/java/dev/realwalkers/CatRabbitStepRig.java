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
import net.minecraft.world.entity.LivingEntity;

/** Original cuboid rigs. A cat's held-up balancing tail is not a recolored fox tail.
 * Rabbit ears respond to rising/falling; the rabbit's tail stays compact at the hip. */
final class CatRabbitStepRig {
    private static final RenderType PIGMENT=RenderType.entityCutoutNoCull(
        ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/lineage/pigment.png"));
    private static final int CAT_BASE=0xb58566, CAT_BACK=0x865f51, CAT_TIP=0xdcb79c,
        RABBIT_BASE=0xe0cbb6, RABBIT_LIGHT=0xf3e6d5, PINK=0xd3938f;
    private static final float[] CAT_TAIL={3.25f,3.05f,2.75f,2.30f};
    private static final ModelPart PARTS=parts();
    private CatRabbitStepRig(){}

    private static void cuboid(PartDefinition root,String name,float x,float y,float z,float w,float h,float d){
        root.addOrReplaceChild(name,CubeListBuilder.create().texOffs(0,0).addBox(x,y,z,w,h,d),PartPose.ZERO);
    }

    private static ModelPart parts(){
        var mesh=new MeshDefinition();var r=mesh.getRoot();
        cuboid(r,"catBase",-1.45f,-1.30f,-.61f,2.90f,1.42f,1.22f);
        cuboid(r,"catMid",-1.02f,-2.44f,-.52f,2.04f,1.24f,1.04f);
        cuboid(r,"catPoint",-.52f,-3.37f,-.42f,1.04f,1.03f,.84f);
        cuboid(r,"catInner",-.70f,-2.64f,-.66f,1.4f,1.83f,.29f);
        cuboid(r,"catRim",-.23f,-2.52f,-.65f,.46f,2.56f,.69f);
        for(int i=0;i<CAT_TAIL.length;i++){
            float w=1.70f-i*.18f;
            cuboid(r,"catTail"+i,-w/2,-.33f,-w/2,w,CAT_TAIL[i]+.56f,w);
        }
        cuboid(r,"rabbitRoot",-1.08f,-2.27f,-.68f,2.16f,2.45f,1.34f);
        cuboid(r,"rabbitInnerRoot",-.66f,-2.04f,-.76f,1.32f,1.99f,.28f);
        cuboid(r,"rabbitBlade",-1.14f,-3.11f,-.60f,2.28f,3.42f,1.21f);
        cuboid(r,"rabbitBladeInner",-.73f,-2.84f,-.67f,1.46f,2.99f,.29f);
        cuboid(r,"rabbitTip",-.86f,-1.52f,-.49f,1.72f,1.82f,.98f);
        cuboid(r,"rabbitTipInner",-.45f,-1.20f,-.55f,.90f,1.29f,.21f);
        cuboid(r,"rabbitPuff",-1.32f,-1.2f,-.1f,2.64f,2.4f,1.71f);
        cuboid(r,"rabbitPuffTop",-.92f,-1.49f,.11f,1.84f,.84f,1.55f);
        cuboid(r,"rabbitPuffEnd",-.88f,-.83f,1.16f,1.76f,1.66f,.94f);
        return LayerDefinition.create(mesh,32,32).bakeRoot();
    }

    private static void draw(PoseStack p,VertexConsumer v,int light,String key,int color){
        PARTS.getChild(key).render(p,v,light,OverlayTexture.NO_OVERLAY,0xff000000|color);
    }

    static void render(CharacterLineage lineage,HumanoidModel<?> model,LivingEntity actor,PoseStack ps,
                       MultiBufferSource out,int light,float age,float stride,float speed,float headYaw){
        var v=out.getBuffer(PIGMENT);
        float gait=Mth.clamp(speed*2.4f,0,1), step=stride*.9f;
        float glance=Mth.clamp(headYaw/45,-1,1), crouch=actor.isCrouching()?1:0;
        float air=actor.onGround()?0:(float)Mth.clamp(actor.getDeltaMovement().y*3.3,-.9,1);
        float seed=(actor.getId()&31)*.317f;
        if(lineage==CharacterLineage.RABBITFOLK){
            rabbit(model,ps,v,light,age,step,gait,glance,crouch,air,seed);
        }else{
            cat(model,ps,v,light,age,step,gait,glance,crouch,seed);
        }
    }

    private static void cat(HumanoidModel<?> m,PoseStack ps,VertexConsumer v,int l,float age,float step,float gait,
                            float glance,float crouch,float seed){
        for(int d:new int[]{-1,1}){
            float event=Mth.sin(age*.19f+d*2.15f+seed);
            float flick=event<.60f?0:11*(event-.60f)*(event-.60f)/.16f;
            ps.pushPose();m.head.translateAndRotate(ps);ps.translate(d*2.62/16,-7.41/16,-.32/16);
            ps.mulPose(Axis.YP.rotationDegrees(d*(9+flick)+glance*8));
            ps.mulPose(Axis.XP.rotationDegrees(3+crouch*13-gait*6+flick*.24f));
            ps.mulPose(Axis.ZP.rotationDegrees(d*(20+flick*.3f)));
            draw(ps,v,l,"catBase",CAT_BACK);draw(ps,v,l,"catMid",CAT_BASE);draw(ps,v,l,"catPoint",CAT_BACK);
            draw(ps,v,l,"catInner",PINK);
            for(int side:new int[]{-1,1}){
                ps.pushPose();ps.translate(side*1.13/16,-.12/16,.006);
                ps.mulPose(Axis.ZP.rotationDegrees(-side*17));
                draw(ps,v,l,"catRim",side==d?CAT_TIP:CAT_BASE);ps.popPose();
            }
            ps.popPose();
        }
        // A thin vertical S-curve with a deliberately delayed loose tip.
        ps.pushPose();m.body.translateAndRotate(ps);ps.translate(0,9.1/16,2.07/16);
        ps.mulPose(Axis.XP.rotationDegrees(134-crouch*35-gait*12));
        ps.mulPose(Axis.ZP.rotationDegrees(glance*9));
        for(int i=0;i<CAT_TAIL.length;i++){
            float wiggle=(1-gait)*Mth.sin(age*.20f+seed-i*.63f)+gait*Mth.sin(step-i*.97f);
            ps.mulPose(Axis.XP.rotationDegrees(i==0?wiggle*9:i==3?28+wiggle*10:13+wiggle*8));
            ps.mulPose(Axis.ZP.rotationDegrees(wiggle*(5+3*i)));
            draw(ps,v,l,"catTail"+i,i==3?CAT_TIP:i%2==0?CAT_BASE:CAT_BACK);
            ps.translate(0,CAT_TAIL[i]/16,0);
        }
        ps.popPose();
    }

    private static void rabbit(HumanoidModel<?> m,PoseStack ps,VertexConsumer v,int l,float age,float step,float gait,
                               float glance,float crouch,float air,float seed){
        for(int d:new int[]{-1,1}){
            float idle=Mth.sin(age*.15f+seed+d*.63f), bounce=Mth.sin(step-d*.39f)*gait;
            ps.pushPose();m.head.translateAndRotate(ps);ps.translate(d*2.05/16,-7.63/16,.21/16);
            ps.mulPose(Axis.YP.rotationDegrees(d*6+glance*13));
            ps.mulPose(Axis.ZP.rotationDegrees(d*(10+gait*5)));
            ps.mulPose(Axis.XP.rotationDegrees(7-crouch*19-air*16+bounce*9));
            draw(ps,v,l,"rabbitRoot",RABBIT_BASE);draw(ps,v,l,"rabbitInnerRoot",PINK);
            ps.translate(0,-2.18/16,0);
            ps.mulPose(Axis.XP.rotationDegrees(-4+idle*4-crouch*13-air*22+
                Mth.sin(step-.95f+d*.42f)*gait*13));
            draw(ps,v,l,"rabbitBlade",RABBIT_LIGHT);draw(ps,v,l,"rabbitBladeInner",PINK);
            ps.translate(0,-2.98/16,0);
            ps.mulPose(Axis.XP.rotationDegrees(-11+idle*7-crouch*9-air*18+
                Mth.sin(step-1.65f+d*.33f)*gait*18));
            draw(ps,v,l,"rabbitTip",RABBIT_LIGHT);draw(ps,v,l,"rabbitTipInner",PINK);
            ps.popPose();
        }
        ps.pushPose();m.body.translateAndRotate(ps);ps.translate(0,9.9/16,2.03/16);
        ps.mulPose(Axis.XP.rotationDegrees(crouch*8+air*13+Mth.sin(step-.4f)*gait*6));
        draw(ps,v,l,"rabbitPuff",RABBIT_BASE);draw(ps,v,l,"rabbitPuffTop",RABBIT_LIGHT);
        draw(ps,v,l,"rabbitPuffEnd",RABBIT_LIGHT);ps.popPose();
    }
}
