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

/** Body geometry only: facial features stay on the wearer's skin and limbs follow the native pose. */
final class LineageEarthModels {
    private static final RenderType PIGMENT = RenderType.entityCutoutNoCull(
        ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/lineage/pigment.png"));
    private static final ModelPart KIT = parts();

    private LineageEarthModels() {}

    private static ModelPart parts() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();

        box(root, "dwarf_brow", -1.58f, -.72f, -.54f, 3.16f, .72f, .70f);
        box(root, "dwarf_beard", -3.52f, -.18f, -1.5f, 7.04f, 1.72f, 1.94f);
        box(root, "dwarf_beard_mid", -2.67f, 1.12f, -1.42f, 5.34f, 1.35f, 1.73f);
        box(root, "dwarf_beard_tip", -1.63f, 2.12f, -1.26f, 3.26f, 1.1f, 1.43f);
        box(root, "dwarf_braid", -.48f, .16f, -.48f, .96f, 2.96f, .96f);
        box(root, "dwarf_binding", -.56f, 2.30f, -.56f, 1.12f, .45f, 1.12f);
        box(root, "dwarf_shoulder", -1.5f, -.44f, -2.22f, 3f, 2.33f, 4.44f);

        box(root, "orc_jaw", -3.86f, -.17f, -1.58f, 7.72f, 1.93f, 2.50f);
        box(root, "orc_chin", -2.74f, 1.22f, -1.79f, 5.48f, .92f, 1.97f);
        box(root, "orc_cheek", -1.34f, -.47f, -.52f, 2.68f, 1.39f, 1.19f);
        box(root, "orc_tusk", -.47f, -1.25f, -.55f, .94f, 1.75f, 1.10f);
        box(root, "orc_tusk_tip", -.275f, -1.89f, -.36f, .55f, .81f, .72f);
        box(root, "orc_deltoid", -1.60f, -1.15f, -2.33f, 3.2f, 3.10f, 4.66f);
        box(root, "orc_deltoid_top", -1.18f, -1.81f, -1.74f, 2.36f, 1.16f, 3.48f);

        box(root, "goblin_ear", -.24f, -.89f, -.66f, 3.05f, 1.78f, 1.32f);
        box(root, "goblin_ear_tip", 2.24f, -.54f, -.45f, 1.54f, 1.08f, .90f);
        box(root, "goblin_ear_edge", 3.34f, -.29f, -.24f, .94f, .58f, .48f);
        box(root, "goblin_inner", .13f, -.46f, -.705f, 2.46f, .92f, .22f);
        box(root, "goblin_bridge", -.49f, -.82f, -.80f, .98f, 1.86f, 1.1f);
        box(root, "goblin_nose", -.60f, .04f, -1.59f, 1.20f, .85f, 1.31f);
        box(root, "goblin_nose_end", -.39f, .66f, -1.56f, .78f, .55f, .70f);

        return LayerDefinition.create(mesh, 32, 32).bakeRoot();
    }

    private static void box(PartDefinition root, String name, float x, float y, float z, float w, float h, float d) {
        root.addOrReplaceChild(name, CubeListBuilder.create().texOffs(0, 0).addBox(x, y, z, w, h, d), PartPose.ZERO);
    }

    private static void at(PoseStack ps, ModelPart parent, float x, float y, float z) {
        ps.pushPose();
        parent.translateAndRotate(ps);
        ps.translate(x / 16f, y / 16f, z / 16f);
    }

    private static void draw(PoseStack ps, VertexConsumer out, int light, int rgb, String name) {
        KIT.getChild(name).render(ps, out, light, OverlayTexture.NO_OVERLAY, 0xff000000 | rgb);
    }

    static void render(CharacterLineage lineage, HumanoidModel<?> model, PoseStack ps,
                       MultiBufferSource buffers, int light, float age) {
        var out = buffers.getBuffer(PIGMENT);
        switch (lineage) {
            case DWARF -> dwarf(model, ps, out, light, age);
            case ORC -> orc(model, ps, out, light);
            case GOBLIN -> goblin(model, ps, out, light, age);
            default -> {}
        }
    }

    private static void dwarf(HumanoidModel<?> model, PoseStack ps, VertexConsumer out, int light, float age) {
        // The brow sits above the ordinary visible skin eyes. Three beard tiers narrow toward the chest.
        for (int s : new int[]{-1, 1}) {
            at(ps, model.head, s * 1.93f, -5.46f, -4.05f);
            ps.mulPose(Axis.ZP.rotationDegrees(-s * 9));
            draw(ps, out, light, 0x54342e, "dwarf_brow");
            ps.popPose();
        }
        at(ps, model.head, 0, -.22f, -3.73f);
        draw(ps, out, light, 0x624035, "dwarf_beard");
        draw(ps, out, light, 0x805540, "dwarf_beard_mid");
        draw(ps, out, light, 0x52352c, "dwarf_beard_tip");
        ps.popPose();
        for (int s : new int[]{-1, 1}) {
            at(ps, model.head, s * 1.82f, .42f, -5.05f);
            ps.mulPose(Axis.ZP.rotationDegrees(s * (12 + 2f * Mth.sin(age * .13f))));
            draw(ps, out, light, 0x9b6949, "dwarf_braid");
            draw(ps, out, light, 0xc09a5d, "dwarf_binding");
            ps.popPose();
            at(ps, s < 0 ? model.rightArm : model.leftArm, s * .86f, 0, 0);
            draw(ps, out, light, 0x6d584e, "dwarf_shoulder");
            ps.popPose();
        }
    }

    private static void orc(HumanoidModel<?> model, PoseStack ps, VertexConsumer out, int light) {
        at(ps, model.head, 0, -.55f, -3.63f);
        draw(ps, out, light, 0x627445, "orc_jaw");
        draw(ps, out, light, 0x4d5e39, "orc_chin");
        ps.popPose();
        for (int s : new int[]{-1, 1}) {
            at(ps, model.head, s * 2.72f, -1.65f, -3.98f);
            draw(ps, out, light, 0x7e8a57, "orc_cheek");
            ps.popPose();
            at(ps, model.head, s * 2.78f, -.32f, -4.88f);
            ps.mulPose(Axis.ZP.rotationDegrees(-s * 13));
            ps.mulPose(Axis.XP.rotationDegrees(-10));
            draw(ps, out, light, 0xe1c9a1, "orc_tusk");
            draw(ps, out, light, 0xf6e8c8, "orc_tusk_tip");
            ps.popPose();
            at(ps, s < 0 ? model.rightArm : model.leftArm, s * 1.42f, .28f, 0);
            draw(ps, out, light, 0x667648, "orc_deltoid");
            draw(ps, out, light, 0x7e8b5a, "orc_deltoid_top");
            ps.popPose();
        }
    }

    private static void goblin(HumanoidModel<?> model, PoseStack ps, VertexConsumer out, int light, float age) {
        at(ps, model.head, 0, -2.56f, -4.07f);
        draw(ps, out, light, 0x9a9b56, "goblin_bridge");
        draw(ps, out, light, 0xb1a563, "goblin_nose");
        draw(ps, out, light, 0x85814a, "goblin_nose_end");
        ps.popPose();
        for (int s : new int[]{-1, 1}) {
            at(ps, model.head, s * 3.81f, -3.25f, .05f);
            // Mirror on X via a half-turn, retaining positive scaling and correct outward faces.
            if (s < 0) ps.mulPose(Axis.YP.rotationDegrees(180));
            ps.mulPose(Axis.ZP.rotationDegrees(-17 + 3.2f * Mth.sin(age * .17f + s)));
            ps.mulPose(Axis.YP.rotationDegrees(-s * 18));
            draw(ps, out, light, 0x8f9654, "goblin_ear");
            draw(ps, out, light, 0x9da25d, "goblin_ear_tip");
            draw(ps, out, light, 0x7f854b, "goblin_ear_edge");
            if (s < 0) ps.translate(0, 0, 1.18f / 16f);
            draw(ps, out, light, 0xa97c62, "goblin_inner");
            ps.popPose();
        }
    }
}
