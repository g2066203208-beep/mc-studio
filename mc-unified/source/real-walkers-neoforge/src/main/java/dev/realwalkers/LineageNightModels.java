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

/** Original race silhouettes on the native head, body and arm anchors. The skin and equipment stay live. */
final class LineageNightModels {
    private static final RenderType PIGMENT = RenderType.entityCutoutNoCull(
        ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/lineage/pigment.png"));
    private static final ModelPart PARTS = mesh();

    private LineageNightModels() {}

    private static void part(PartDefinition root, String name, float... boxes) {
        var builder = CubeListBuilder.create().texOffs(0, 0);
        for (int i = 0; i < boxes.length; i += 6)
            builder.addBox(boxes[i], boxes[i+1], boxes[i+2], boxes[i+3], boxes[i+4], boxes[i+5]);
        root.addOrReplaceChild(name, builder, PartPose.ZERO);
    }

    private static ModelPart mesh() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        // Flat crown and projecting muzzle: side profile does not read as cat ears on a flat human head.
        part(root, "wolfJaw", -2.35f,-2.45f,-6.72f,4.7f,2.3f,2.88f,
            -1.67f,-2.85f,-7.45f,3.34f,1.95f,1.05f);
        part(root, "wolfSnout", -1.24f,-2.9f,-7.74f,2.48f,.86f,.55f);
        part(root, "wolfChin", -1.42f,-.64f,-6.96f,2.84f,.79f,2.56f);
        part(root, "wolfEar", -1.05f,-1.87f,-.91f,2.1f,1.91f,1.82f,
            -.72f,-3.26f,-.74f,1.44f,1.64f,1.45f, -.37f,-3.96f,-.49f,.74f,.83f,.96f);
        part(root, "wolfEarInset", -.48f,-2.47f,-.98f,.96f,1.88f,.25f);
        part(root, "wolfCheek", 0,-1,-.71f,1.52f,2.76f,2.3f,
            .46f,1.05f,-.16f,.71f,1.28f,1.62f);
        // The shoulder bulk follows the arm rather than a fixed armor-like rectangle.
        part(root, "wolfShoulder", -.4f,-2.8f,-2.4f,3.35f,3.1f,5.07f,
            1.45f,.2f,-1.87f,1.69f,2.82f,4.19f);
        part(root, "wolfTuft", -.62f,-.83f,-.28f,1.24f,3.14f,1.24f);
        part(root, "wolfMantle", -2.5f,-.47f,1.71f,5,3.39f,2.05f,
            -1.7f,2.43f,2.12f,3.4f,2.47f,1.64f);
        part(root, "wolfTailBase", -1.36f,-.08f,-1.19f,2.72f,3.39f,2.38f);
        part(root, "wolfTailMid", -1.7f,-.19f,-1.38f,3.4f,3.48f,2.76f);
        part(root, "wolfTailTip", -1.29f,-.12f,-1.04f,2.58f,1.92f,2.08f,
            -.74f,1.66f,-.67f,1.48f,1.25f,1.34f);

        // The vampire's upright pointed collar and swept ears keep the cheekbones and selected eyes visible.
        part(root, "vampireEar", -.45f,-1.29f,-.7f,1.23f,2.48f,1.68f,
            .44f,-1.25f,-.49f,1.3f,1.38f,1.13f,
            1.48f,-1.26f,-.33f,1.05f,.72f,.77f);
        part(root, "vampireEarFold", 0,-.61f,-.76f,1.63f,1.13f,.32f);
        part(root, "vampireFang", -.39f,-.17f,-.46f,.78f,1.1f,.61f,
            -.24f,.77f,-.42f,.48f,.55f,.48f, -.12f,1.19f,-.37f,.24f,.27f,.27f);
        part(root, "collarBack", -3.26f,-2.83f,-.14f,6.52f,4.73f,.65f,
            -2.52f,-3.58f,.03f,5.04f,1.36f,.45f);
        part(root, "collarWing", -.03f,-1.84f,-.16f,2.05f,4.22f,.75f,
            1.39f,-3.14f,-.1f,.87f,2.18f,.57f,
            1.88f,-3.64f,-.04f,.56f,.83f,.44f);
        part(root, "collarLining", .08f,-1.67f,-.29f,1.74f,3.49f,.24f,
            1.42f,-2.92f,-.23f,.61f,1.59f,.24f);
        part(root, "collarClasp", -.62f,-.4f,-.29f,1.24f,.8f,.57f);
        return LayerDefinition.create(mesh, 32, 32).bakeRoot();
    }

    private static void anchor(PoseStack poses, ModelPart nativePart, float x, float y, float z) {
        poses.pushPose();
        nativePart.translateAndRotate(poses);
        shift(poses, x, y, z);
    }

    private static void shift(PoseStack poses, float x, float y, float z) {
        poses.translate(x / 16f, y / 16f, z / 16f);
    }

    private static void draw(PoseStack poses, VertexConsumer vertices, int light, String part, int rgb) {
        PARTS.getChild(part).render(poses, vertices, light, OverlayTexture.NO_OVERLAY, 0xff000000 | rgb);
    }

    static void render(CharacterLineage lineage, HumanoidModel<?> model, PoseStack poses,
                       MultiBufferSource buffers, int light, float age) {
        if (lineage != CharacterLineage.WEREWOLF && lineage != CharacterLineage.VAMPIRE) return;
        var vertices = buffers.getBuffer(PIGMENT);
        if (lineage == CharacterLineage.WEREWOLF) wolf(model, poses, vertices, light, age);
        else vampire(model, poses, vertices, light);
    }

    private static void wolf(HumanoidModel<?> model, PoseStack poses, VertexConsumer vertices, int light, float age) {
        anchor(poses, model.head, 0, 0, 0);
        draw(poses, vertices, light, "wolfJaw", 0x6b6573);
        draw(poses, vertices, light, "wolfChin", 0xaba0a2);
        draw(poses, vertices, light, "wolfSnout", 0x292730);
        poses.popPose();

        for (int side = -1; side <= 1; side += 2) {
            anchor(poses, model.head, side * 2.85f, -7.56f, .74f);
            poses.mulPose(Axis.ZP.rotationDegrees(side * (23 + 4 * Mth.sin(age * .12f + side))));
            poses.mulPose(Axis.XP.rotationDegrees(-19));
            draw(poses, vertices, light, "wolfEar", 0x554d60);
            draw(poses, vertices, light, "wolfEarInset", 0xae7e8a);
            poses.popPose();

            anchor(poses, model.head, side * 3.91f, -2.96f, -2.43f);
            if (side < 0) poses.scale(-1, 1, 1);
            draw(poses, vertices, light, "wolfCheek", 0x766d7c);
            poses.popPose();

            var arm = side < 0 ? model.rightArm : model.leftArm;
            anchor(poses, arm, side * 1.19f, 0, 0);
            if (side < 0) poses.scale(-1, 1, 1);
            draw(poses, vertices, light, "wolfShoulder", 0x514c5f);
            for (int i = 0; i < 2; i++) {
                poses.pushPose();
                shift(poses, 2.48f, .46f + i * .79f, .99f - i * 1.74f);
                poses.mulPose(Axis.ZP.rotationDegrees(-26 + i * 12));
                draw(poses, vertices, light, "wolfTuft", i == 0 ? 0x817682 : 0x686176);
                poses.popPose();
            }
            poses.popPose();
        }

        anchor(poses, model.body, 0, 0, 0);
        draw(poses, vertices, light, "wolfMantle", 0x5e5568);
        poses.popPose();

        float stride = model.rightLeg.xRot - model.leftLeg.xRot;
        anchor(poses, model.body, 0, 8.85f, 2.82f);
        poses.mulPose(Axis.XP.rotationDegrees(57 + 4 * Mth.cos(age * .14f)));
        poses.mulPose(Axis.ZP.rotationDegrees(9 * Mth.sin(age * .17f) + 13 * stride));
        draw(poses, vertices, light, "wolfTailBase", 0x5e5568);
        shift(poses, 0, 3.15f, 0);
        poses.mulPose(Axis.XP.rotationDegrees(-26));
        draw(poses, vertices, light, "wolfTailMid", 0x766b7c);
        shift(poses, 0, 3.19f, 0);
        poses.mulPose(Axis.XP.rotationDegrees(-31));
        draw(poses, vertices, light, "wolfTailTip", 0x433b52);
        poses.popPose();
    }

    private static void vampire(HumanoidModel<?> model, PoseStack poses, VertexConsumer vertices, int light) {
        for (int side = -1; side <= 1; side += 2) {
            anchor(poses, model.head, side * 4.1f, -3.75f, .01f);
            poses.mulPose(Axis.ZP.rotationDegrees(-side * 27));
            if (side < 0) poses.scale(-1, 1, 1);
            draw(poses, vertices, light, "vampireEar", 0xb48b89);
            draw(poses, vertices, light, "vampireEarFold", 0x86535f);
            poses.popPose();

            anchor(poses, model.head, side * 1.39f, -1.91f, -4.28f);
            poses.mulPose(Axis.ZP.rotationDegrees(side * 10));
            draw(poses, vertices, light, "vampireFang", 0xffe7c6);
            poses.popPose();

            anchor(poses, model.body, side * 2.36f, 1.2f, 1.85f);
            poses.mulPose(Axis.YP.rotationDegrees(side * -48));
            if (side < 0) poses.scale(-1, 1, 1);
            draw(poses, vertices, light, "collarWing", 0x382437);
            draw(poses, vertices, light, "collarLining", 0x763648);
            poses.popPose();
        }
        anchor(poses, model.body, 0, 1.15f, 2.41f);
        poses.mulPose(Axis.XP.rotationDegrees(-9));
        draw(poses, vertices, light, "collarBack", 0x392739);
        poses.popPose();
        anchor(poses, model.body, 0, 2.02f, -2.39f);
        draw(poses, vertices, light, "collarClasp", 0xb99664);
        poses.popPose();
    }
}
