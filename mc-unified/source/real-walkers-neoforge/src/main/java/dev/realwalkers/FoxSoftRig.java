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

/** Original articulated cuboids. No surface smoothing, rounded mesh, imported geometry or keys. */
final class FoxSoftRig {
    private static final RenderType MAT=RenderType.entityCutoutNoCull(
        ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/lineage/pigment.png"));
    private static final float[] WIDTH={3.1f,4.6f,5.8f,6.0f,4.85f,3.4f,1.75f};
    private static final float[] HEIGHT={2.7f,3.9f,4.45f,4.6f,3.8f,2.75f,1.5f};
    private static final float[] LENGTH={2.1f,2.75f,3.35f,3.4f,2.55f,2.2f,1.55f};
    private static final float[] BEND={-29,4,7,10,12,8,5};
    private static final int RUSSET=0xbf784f, SHADE=0x985738, GOLD=0xd38c56, CREAM=0xf0d5ad, TIP=0xffe7c7, EAR=0xe1aaa1, DARK=0x643c35;
    private static final ModelPart PIECES=pieces();
    private FoxSoftRig(){}
    private static void cuboid(PartDefinition root,String name,float x,float y,float z,float w,float h,float d){
        root.addOrReplaceChild(name,CubeListBuilder.create().texOffs(0,0).addBox(x,y,z,w,h,d),PartPose.ZERO);
    }
    private static ModelPart pieces(){
        var mesh=new MeshDefinition();var r=mesh.getRoot();
        // Small slanted bars build the rim. Three progressively narrower blocks fill the inner step.
        cuboid(r,"earBase",-1.54f,-1.65f,-.72f,3.08f,1.72f,1.41f);
        cuboid(r,"earMiddle",-1.11f,-3.59f,-.56f,2.22f,2.03f,1.13f);
        cuboid(r,"earPoint",-.52f,-4.59f,-.39f,1.04f,1.1f,.78f);
        cuboid(r,"earBar",-.30f,-3.96f,-.69f,.60f,3.96f,.73f);
        cuboid(r,"earShade",-.97f,-1.43f,-.82f,1.94f,.96f,.26f);
        cuboid(r,"earIn",-.64f,-2.68f,-.67f,1.28f,1.32f,.25f);
        cuboid(r,"earTip",-.27f,-3.41f,-.55f,.54f,.80f,.21f);
        cuboid(r,"earTuft",-.32f,-.88f,-.49f,.64f,.89f,1.02f);
        for(int i=0;i<WIDTH.length;i++){
            float w=WIDTH[i],h=HEIGHT[i],len=LENGTH[i]+(i==6?.12f:.67f);
            // Root overlap keeps segments attached even at the maximum bend.
            cuboid(r,"tail"+i,-w/2,-h/2,-.46f,w,h,len);
            if(i>0&&i<6){
                float capW=w*.81f,capH=h*.73f;
                cuboid(r,"cap"+i,-capW/2,-capH/2,-.45f,capW,capH,len*.96f);
                cuboid(r,"frill"+i,-.23f,-.44f,.38f,.65f,.88f,len*.71f);
            }
        }
        return LayerDefinition.create(mesh,32,32).bakeRoot();
    }
    private static void draw(PoseStack ps,VertexConsumer v,int light,String part,int color){
        PIECES.getChild(part).render(ps,v,light,OverlayTexture.NO_OVERLAY,0xff000000|color);
    }
    static void render(HumanoidModel<?> m,PoseStack ps,MultiBufferSource buffers,int light,
                       float age,float stride,float speed,float glance,boolean crouched){
        var v=buffers.getBuffer(MAT);float gait=Mth.clamp(speed*2.2f,0,1), phase=stride*.67f;
        float look=Mth.clamp(glance/45,-1,1), s=crouched?1:0;
        for(int d:new int[]{-1,1}){
            float twitch=Mth.sin(age*.13f+d*1.77f);float flick=5*Math.max(0,twitch*twitch*twitch*twitch*twitch);
            ps.pushPose();m.head.translateAndRotate(ps);ps.translate(d*2.65/16,-7.05/16,.65/16);
            ps.mulPose(Axis.ZP.rotationDegrees(d*(19+4*gait+flick)+look*4));
            ps.mulPose(Axis.YP.rotationDegrees(d*(9+flick)+look*12));
            ps.mulPose(Axis.XP.rotationDegrees(6+s*13-gait*9+4*Mth.sin(phase+d*.7f)*gait));
            draw(ps,v,light,"earBase",SHADE);draw(ps,v,light,"earMiddle",RUSSET);draw(ps,v,light,"earPoint",DARK);
            for(int edge:new int[]{-1,1}){
                ps.pushPose();ps.translate(edge*1.42/16,.02,-.007);
                ps.mulPose(Axis.ZP.rotationDegrees(-edge*20));
                draw(ps,v,light,"earBar",edge==d?GOLD:RUSSET);ps.popPose();
            }
            draw(ps,v,light,"earShade",CREAM);draw(ps,v,light,"earIn",EAR);draw(ps,v,light,"earTip",EAR);
            ps.pushPose();ps.translate(d*1.31/16,-.19/16,.025);ps.mulPose(Axis.ZP.rotationDegrees(d*32));
            draw(ps,v,light,"earTuft",SHADE);ps.popPose();ps.popPose();
        }
        ps.pushPose();m.body.translateAndRotate(ps);ps.translate(0,8.95/16,1.88/16);
        for(int i=0;i<WIDTH.length;i++){
            float response=(1-gait)*Mth.sin(age*.18f-i*.69f)+gait*Mth.sin(phase-i*.82f);
            // Nested pivots: each child follows the parent, then contributes its own delayed sway.
            ps.mulPose(Axis.XP.rotationDegrees(BEND[i]+response*(i==0?3:2.1f)+s*(i==0?-9:1.1f)));
            ps.mulPose(Axis.YP.rotationDegrees(response*(i==0?10:3.05f)+look*(i==0?4:0)));
            int body=i>=5?CREAM:i==4?0xd8a16c:i==0?SHADE:RUSSET;
            draw(ps,v,light,"tail"+i,i==6?TIP:body);
            if(i>0&&i<6){
                for(int layer:new int[]{-1,1}){
                    ps.pushPose();ps.mulPose(Axis.ZP.rotationDegrees(layer*(i%2==0?19:23)));
                    ps.translate(layer*.40/16,-.20/16,0);
                    draw(ps,v,light,"cap"+i,i>=4?CREAM:layer<0?GOLD:SHADE);
                    ps.popPose();
                }
                ps.pushPose();ps.translate((i%2==0?-1:1)*(WIDTH[i]*.37)/16,-1.25/16,.05);
                ps.mulPose(Axis.YP.rotationDegrees(i%2==0?-13:12));
                draw(ps,v,light,"frill"+i,i>=4?TIP:GOLD);ps.popPose();
            }
            ps.translate(0,0,LENGTH[i]/16);
        }
        ps.popPose();
    }
}
