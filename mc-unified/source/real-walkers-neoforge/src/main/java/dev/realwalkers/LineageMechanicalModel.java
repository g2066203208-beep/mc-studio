package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Original mechanical shell. All parts follow the actor's native pivots; this layer never changes gameplay state. */
final class LineageMechanicalModel {
    private static final ResourceLocation PIGMENT =
        ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/lineage/pigment.png");
    private static final RenderType METAL = RenderType.entityCutoutNoCull(PIGMENT);
    private static final int IRON = 0xff464b50, DARK = 0xff252a30, EDGE = 0xff676c6a;
    private static final int BRASS = 0xff927046, RIVET = 0xffcba268;
    private static final ModelPart PARTS = bake();

    private LineageMechanicalModel() {}

    private static ModelPart bake() {
        var mesh = new MeshDefinition();
        var p = mesh.getRoot();

        // Recessed sensor band, trapezoid impression formed by stepped face plates.
        box(p,"head", -4.12f,-8.25f,-4.12f,8.24f,8.37f,8.24f);
        box(p,"crown",-3.72f,-8.68f,-3.4f,7.44f,1.22f,6.8f);
        box(p,"jaw",-3.48f,-2.8f,-4.49f,6.96f,2.88f,1.1f);
        box(p,"visor",-3.52f,-6.17f,-4.47f,7.04f,2.63f,.5f);
        box(p,"eye",-1.12f,-5.57f,-4.69f,2.24f,.61f,.35f);
        box(p,"temple",-0.75f,-2.25f,-2.48f,1.5f,4.5f,4.96f);
        box(p,"bearing",-.27f,-1.49f,-1.48f,.54f,2.98f,2.96f);
        box(p,"headRivet",-.32f,-.32f,-.24f,.64f,.64f,.48f);

        // Chest rails frame a recessed core; back radiator keeps the silhouette readable in reverse.
        box(p,"chassis",-4.13f,-.11f,-2.16f,8.26f,12.25f,4.32f);
        box(p,"collar",-4.57f,.22f,-2.35f,9.14f,1.5f,5.17f);
        box(p,"waist",-4.25f,9.44f,-2.43f,8.5f,1.46f,4.86f);
        box(p,"sash",-4.04f,10.9f,-2.56f,8.08f,.48f,5.12f);
        box(p,"cradle",-2.25f,2.92f,-2.85f,4.5f,5.2f,.9f);
        box(p,"cradleInset",-1.56f,3.6f,-3.02f,3.12f,3.8f,.29f);
        box(p,"coreLeft",-1.01f,4.9f,-3.29f,2.02f,1.21f,.51f);
        box(p,"coreRight",-.63f,4.46f,-3.28f,1.26f,2.09f,.51f);
        box(p,"radiator",-2.77f,2.13f,1.72f,5.54f,6.34f,1.27f);
        box(p,"fin",-2.38f,-.27f,-.22f,4.76f,.54f,.44f);

        // Shared left/right pieces are positioned relative to each vanilla arm pivot.
        box(p,"pauldron",-2.13f,-2.53f,-2.68f,4.26f,3.48f,5.36f);
        box(p,"rail",-1.58f,-2.82f,-1.87f,3.16f,.73f,3.74f);
        box(p,"upperArm",-2.07f,.56f,-2.09f,4.14f,4.7f,4.18f);
        box(p,"elbow",-2.11f,4.47f,-2.23f,4.22f,1.55f,4.46f);
        box(p,"forearm",-2.18f,6.15f,-2.15f,4.36f,4.02f,4.3f);
        box(p,"forestrip",-.79f,6.8f,-2.45f,1.58f,2.65f,.58f);

        box(p,"thigh",-2.08f,-.06f,-2.09f,4.16f,5.72f,4.18f);
        box(p,"knee",-1.45f,4.73f,-2.44f,2.90f,2.10f,.82f);
        box(p,"shin",-2.15f,6.32f,-2.19f,4.30f,4.25f,4.38f);
        box(p,"boot",-2.19f,10.3f,-2.8f,4.38f,1.71f,4.95f);
        box(p,"sole",-2.18f,11.59f,-2.82f,4.36f,.45f,4.98f);
        return LayerDefinition.create(mesh, 32, 32).bakeRoot();
    }

    private static void box(PartDefinition root, String name, float x, float y, float z,
                            float width, float height, float depth) {
        root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(0,0)
            .addBox(x,y,z,width,height,depth), PartPose.ZERO);
    }

    private static void part(PoseStack ps, VertexConsumer vertices, int light, int color, String name) {
        PARTS.getChild(name).render(ps, vertices, light, OverlayTexture.NO_OVERLAY, color);
    }

    private static void offsetPart(PoseStack ps, VertexConsumer v, int light, int tint, String name,
                                   float x,float y,float z) {
        ps.pushPose();
        ps.translate(x/16f,y/16f,z/16f);
        part(ps,v,light,tint,name);
        ps.popPose();
    }

    static void render(HumanoidModel<?> model, PoseStack ps, MultiBufferSource buffers, int light, float age) {
        var v = buffers.getBuffer(METAL);
        int green = 218 + (int)(18 * Mth.sin(age * .085f));
        int glow = 0xff6800cd | (green << 8);

        if (model.head.visible) {
            anchor(ps,model.head);
            part(ps,v,light,IRON,"head");
            part(ps,v,light,EDGE,"crown");
            part(ps,v,light,EDGE,"jaw");
            part(ps,v,light,DARK,"visor");
            for(int side : new int[]{-1,1}) {
                offsetPart(ps,v,LightTexture.FULL_BRIGHT,glow,"eye",side*1.7f,0,0);
                offsetPart(ps,v,light,DARK,"temple",side*4.25f,-4.66f,0);
                offsetPart(ps,v,light,BRASS,"bearing",side*4.99f,-4.66f,0);
                offsetPart(ps,v,light,RIVET,"headRivet",side*3.2f,-1.6f,-4.49f);
            }
            ps.popPose();
        }
        if (model.body.visible) {
            anchor(ps,model.body);
            part(ps,v,light,IRON,"chassis");
            part(ps,v,light,EDGE,"collar");
            part(ps,v,light,EDGE,"waist");
            part(ps,v,light,BRASS,"sash");
            part(ps,v,light,BRASS,"cradle");
            part(ps,v,light,DARK,"cradleInset");
            part(ps,v,LightTexture.FULL_BRIGHT,glow,"coreLeft");
            part(ps,v,LightTexture.FULL_BRIGHT,glow,"coreRight");
            part(ps,v,light,DARK,"radiator");
            for(int i=0;i<4;i++) offsetPart(ps,v,light,EDGE,"fin",0,3.17f+i*1.35f,3.01f);
            ps.popPose();
        }
        arm(model.rightArm,ps,v,light,-1);
        arm(model.leftArm,ps,v,light,1);
        leg(model.rightLeg,ps,v,light);
        leg(model.leftLeg,ps,v,light);
    }

    private static void anchor(PoseStack ps,ModelPart nativePart) {
        ps.pushPose();
        nativePart.translateAndRotate(ps);
    }

    private static void arm(ModelPart limb, PoseStack ps, VertexConsumer v, int light, int side) {
        if (!limb.visible) return;
        anchor(ps,limb);
        // The standard arm pivot is displaced one model unit from the arm-box center.
        ps.translate(side / 16f,0,0);
        part(ps,v,light,IRON,"upperArm");
        part(ps,v,light,EDGE,"pauldron");
        part(ps,v,light,BRASS,"rail");
        part(ps,v,light,DARK,"elbow");
        part(ps,v,light,IRON,"forearm");
        part(ps,v,light,EDGE,"forestrip");
        ps.popPose();
    }

    private static void leg(ModelPart limb, PoseStack ps, VertexConsumer v, int light) {
        if (!limb.visible) return;
        anchor(ps,limb);
        part(ps,v,light,IRON,"thigh");
        part(ps,v,light,BRASS,"knee");
        part(ps,v,light,EDGE,"shin");
        part(ps,v,light,IRON,"boot");
        part(ps,v,light,DARK,"sole");
        ps.popPose();
    }
}
