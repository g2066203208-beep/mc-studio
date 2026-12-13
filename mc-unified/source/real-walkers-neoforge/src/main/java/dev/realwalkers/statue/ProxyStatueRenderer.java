package dev.realwalkers.statue;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = "realwalkers", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ProxyStatueRenderer extends EntityRenderer<ProxyStatueEntity> {
    private record SkinKey(java.util.UUID id, String name, String textures) {}
    private final Map<SkinKey, CompletableFuture<PlayerSkin>> skins = new LinkedHashMap<>(32, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<SkinKey, CompletableFuture<PlayerSkin>> entry) {
            return size() > 128;
        }
    };
    private record Inspection(long tick, boolean intact) {}
    private final Map<ProxyStatueEntity, Inspection> inspections = new java.util.WeakHashMap<>();
    private final PlayerModel<LivingEntity> wide, slim;

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ProxyStatueTypes.type(), ProxyStatueRenderer::new);
    }

    private ProxyStatueRenderer(EntityRendererProvider.Context context) {
        super(context);
        wide = bake(false);
        slim = bake(true);
        shadowRadius = 0;
    }

    private static PlayerModel<LivingEntity> bake(boolean slim) {
        var mesh = PlayerModel.createMesh(new CubeDeformation(.01875f), slim);
        var model = new PlayerModel<LivingEntity>(LayerDefinition.create(mesh, 64, 64).bakeRoot(), slim);
        model.rightLeg.x = -2;
        model.leftLeg.x = 2;
        // Vanilla slim arms are half a model pixel lower; snap the display to whole terrain voxels.
        model.rightArm.y = model.leftArm.y = 2;
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
        return model;
    }

    private boolean intact(ProxyStatueEntity entity, int yaw) {
        var level = entity.level();
        long now = level.getGameTime();
        Inspection previous = inspections.get(entity);
        if (previous != null && now - previous.tick() < 20 && now >= previous.tick()) return previous.intact();
        var base = entity.blockPosition();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean valid = true;
        net.minecraft.world.level.chunk.ChunkAccess cached = null;
        int cx = Integer.MIN_VALUE, cz = Integer.MIN_VALUE;
        for (var voxel : GodBoneBlueprint.cells(entity.slim())) {
            var at = GodBoneBlueprint.rotate(voxel, yaw);
            pos.set(base.getX() + at.x(), base.getY() + at.y(), base.getZ() + at.z());
            int x = pos.getX() >> 4, z = pos.getZ() >> 4;
            if (x != cx || z != cz) {
                cached = level.getChunk(x, z, ChunkStatus.FULL, false);
                cx = x;
                cz = z;
            }
            if (cached == null || !cached.getBlockState(pos).is(GodBoneBlock.block())) {
                valid = false;
                break;
            }
        }
        inspections.put(entity, new Inspection(now, valid));
        return valid;
    }

    private PlayerSkin skin(ProxyStatueEntity entity) {
        Minecraft client = Minecraft.getInstance();
        if (client.getConnection() != null) {
            var player = client.getConnection().getPlayerInfo(entity.proxyId());
            if (player != null && player.getSkin().textureUrl() != null) return player.getSkin();
        }
        var profile = entity.skinProfile();
        String textures = profile.getProperties().get("textures").stream()
            .findFirst().map(com.mojang.authlib.properties.Property::value).orElse("");
        if (textures.isEmpty()) return null;
        var key = new SkinKey(profile.getId(), profile.getName(), textures);
        var future = skins.computeIfAbsent(key, ignored -> client.getSkinManager().getOrLoad(profile));
        return future.isCompletedExceptionally() || future.isCancelled() ? null : future.getNow(null);
    }

    @Override public void render(ProxyStatueEntity entity, float yaw, float partial, PoseStack pose,
                                MultiBufferSource buffers, int light) {
        PlayerSkin skin = skin(entity);
        if (skin == null || skin.textureUrl() == null || (skin.model() == PlayerSkin.Model.SLIM) != entity.slim()) return;
        int facing = Math.floorMod(Math.round(entity.getYRot() / 90f) * 90, 360);
        if (!intact(entity, facing)) return;
        var model = entity.slim() ? slim : wide;
        model.setAllVisible(true); // hat, jacket, sleeves, and trousers are the original second layer
        model.head.yRot = 0;
        model.hat.copyFrom(model.head);
        float scale = 16;
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing));
        pose.scale(-scale, -scale, scale);
        pose.translate(0, -1.5, 0);
        model.renderToBuffer(pose, buffers.getBuffer(model.renderType(skin.texture())), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    @Override public ResourceLocation getTextureLocation(ProxyStatueEntity entity) {
        var skin = skin(entity);
        return skin == null ? DefaultPlayerSkin.get(entity.proxyId()).texture() : skin.texture();
    }
}
