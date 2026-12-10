package dev.realwalkers.aquaticorchestra.client;

import com.mojang.logging.LogUtils;
import dev.realwalkers.aquaticorchestra.ApprovedItems;
import dev.realwalkers.aquaticorchestra.InstrumentItem;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** World-model performance gestures activated by the synchronized instrument use state. */
@Mixin(HumanoidModel.class)
public abstract class HumanoidInstrumentPoseMixin {
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;

    @Inject(
        method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",
        at = @At("TAIL")
    )
    private void aquaticorchestra$addPlayingPose(
        LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks,
        float headYaw, float headPitch, CallbackInfo callback
    ) {
        if (!((Object)this instanceof PlayerModel<?>) || !(entity instanceof Player player)) return;
        if (entity.isUsingItem() || entity.swinging || entity.isSprinting() || entity.isPassenger()
            || entity.isFallFlying() || entity.isVisuallySwimming() || entity.isVisuallyCrawling()
            || entity.isShiftKeyDown() || player.isSpectator() || !entity.isAlive()) {
            trace(player, null, null, ageInTicks);
            return;
        }
        ItemStack main = entity.getMainHandItem(), off = entity.getOffhandItem();
        ResourceLocation id = instrument(main, player);
        InteractionHand hand = InteractionHand.MAIN_HAND;
        if (id == null) {
            id = instrument(off, player);
            hand = InteractionHand.OFF_HAND;
        }
        if (id == null) { trace(player, null, null, ageInTicks); return; }
        boolean mirrored = (entity.getMainArm() == HumanoidArm.LEFT) ^ (hand == InteractionHand.OFF_HAND);
        boolean twoHandPose = (hand == InteractionHand.MAIN_HAND ? off : main).isEmpty();
        // The regular world-render age includes the render partial tick, so
        // the performance gesture uses a smooth client clock; server use gates it.
        float time = ageInTicks + entity.getId() * .73f;
        float weight = .92f;

        // Goals are preview targets in original Blender pixel coordinates,
        // with the right side at -X, forward at -Y and height along +Z.
        // Solve orientation only: no scaling, limb position, hitbox, head
        // rotation, item rendering or original base material changes.
        float rx, ry, rz, lx, ly, lz;
        switch (id.getPath()) {
            case "guitar", "electric" -> {
                rx = -.9f + .95f * sin(time, 5f);
                ry = -7.6f;
                rz = 18.9f + 2.3f * sin(time, 5f);
                lx = 11.85f + .55f * sin(time + 3f, 34f);
                ly = -6.9f;
                lz = 25.8f + .35f * sin(time + 3f, 34f);
            }
            case "bass" -> {
                float pluck = strike(time, 8f);
                rx = -1.9f + .45f * pluck;
                ry = -7.4f - .65f * pluck;
                rz = 17.4f + .38f * pluck;
                lx = 11.65f + .8f * sin(time, 47f);
                ly = -6.65f;
                lz = 26.45f + .50f * sin(time, 47f);
            }
            case "violin" -> {
                float bow=sin(time,20f);
                rx=-2.55f+2.2f*bow; ry=-8.25f; rz=23.25f+.7f*bow;
                lx=5.95f; ly=-8.8f; lz=24.4f+.26f*strike(time,8f);
            }
            case "cello" -> {
                float bow=sin(time,29f);
                rx=-1.45f+2.3f*bow; ry=-8.65f; rz=15.8f+.42f*bow;
                lx=3.35f; ly=-6.9f; lz=20.55f+.27f*strike(time,12f);
            }
            case "handpan" -> {
                rx=-4.15f+.65f*sin(time,22f); ry=-8f; rz=16.7f-1.1f*strike(time,13f);
                lx=4.15f+.65f*sin(time+4f,26f); ly=-8f; lz=16.7f-1.1f*strike(time+6.5f,13f);
            }
            case "harp" -> {
                float right = strike(time, 13f), left = strike(time + 6.5f, 13f);
                rx = -2.55f + 1.45f * sin(time, 27f);
                ry = -6.2f - .75f * right;
                rz = 17.75f + .52f * right;
                lx = 3.55f + 1.28f * sin(time + 7f, 32f);
                ly = -6.15f - .69f * left;
                lz = 17.7f + .51f * left;
            }
            case "flute" -> {
                rx = 1.4f; ry = -7.95f; rz = 25.35f - .26f * strike(time, 8f);
                lx = 8.35f; ly = -7.95f; lz = 25.4f - .31f * strike(time + 3f, 9f);
            }
            case "recorder" -> {
                rx = .1f; ry = -8.2f; rz = 20.3f + .28f * strike(time, 9f);
                lx = 1.35f; ly = -8.05f; lz = 21.7f + .29f * strike(time + 2f, 12f);
            }
            case "trumpet" -> {
                rx = -.7f; ry = -8.7f; rz = 25.65f - .33f * strike(time, 7f);
                lx = 1.0f; ly = -8.55f; lz = 23.0f + .13f * sin(time, 32f);
            }
            case "trombone" -> {
                // Arm gesture only: item slide and hand coupling are still separate work.
                rx = -2.6f; ry = -8.15f - 2.4f * (.5f + .5f * sin(time, 31f));
                rz = 23.75f + .33f * sin(time, 31f);
                lx = 2.3f; ly = -8.45f; lz = 24.05f;
            }
            case "horn" -> {
                rx = -5.1f; ry = -8.7f + .36f * sin(time, 32f); rz = 20.5f;
                lx = 2.7f; ly = -8.9f; lz = 22.3f - .31f * strike(time + 2f, 10f);
            }
            case "saxophone" -> {
                rx = .2f; ry = -8.5f; rz = 18.6f + .25f * strike(time, 8f);
                lx = 2.75f; ly = -8.3f; lz = 21.25f - .32f * strike(time + 3f, 10f);
            }
            case "grand" -> {
                rx = -4.95f + 1.55f * sin(time, 24f);
                ry = -8.0f - .3f * sin(time, 24f);
                rz = 18.15f - .75f * strike(time, 8f);
                lx = 5.0f + 1.75f * sin(time + 8f, 29f);
                ly = -8.05f;
                lz = 18.10f - .76f * strike(time + 3.8f, 8f);
            }
            case "piano" -> {
                rx = -3.9f + .9f * sin(time, 18f); ry = -7.8f;
                rz = 19.15f - .51f * strike(time, 7f);
                lx = 3.9f + 1.07f * sin(time + 4f, 21f); ly = -8.15f;
                lz = 19.1f - .55f * strike(time + 2f, 9f);
            }
            case "sampler" -> {
                rx = -4.15f + .57f * sin(time, 15f); ry = -9.1f;
                rz = 17.55f - 1.25f * strike(time, 8f);
                lx = 3.1f + .58f * sin(time + 6f, 13f); ly = -9.15f;
                lz = 17.6f - 1.28f * strike(time + 4f, 8f);
            }
            case "theremin" -> {
                // Distinct non-contact paths: volume hand varies vertically,
                // while pitch hand moves sideways toward/away from its rod.
                rx = -8.15f; ry = -8.05f;
                rz = 20.55f + 1.18f * sin(time, 43f);
                lx = 6.05f + 1.08f * sin(time + 9f, 37f); ly = -8.3f; lz = 22.75f;
            }
            default -> { return; }
        }
        if (mirrored) {
            aim(leftArm, -rx, ry, rz, weight);
            if (twoHandPose) aim(rightArm, -lx, ly, lz, weight);
        } else {
            aim(rightArm, rx, ry, rz, weight);
            if (twoHandPose) aim(leftArm, lx, ly, lz, weight);
        }
        trace(player, id.getPath(), hand, ageInTicks);
        // PlayerModel calls super first then copies both sleeves from the
        // corresponding arms itself, so this hook naturally keeps them in sync.
    }

    @Unique private static final Logger aquaticorchestra$LOG = LogUtils.getLogger();
    @Unique private String aquaticorchestra$traced;
    @Unique private InteractionHand aquaticorchestra$tracedHand;
    @Unique private float aquaticorchestra$traceAt;
    @Unique private boolean aquaticorchestra$tracedMovement;

    @Unique
    private static ResourceLocation instrument(ItemStack stack, Player player) {
        if (stack.isEmpty() || !InstrumentItem.isPlaying(stack,player)) return null;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return "aquaticorchestra".equals(id.getNamespace()) && ApprovedItems.ALL.contains(id.getPath()) ? id : null;
    }

    @Unique
    private void trace(Player player, String key, InteractionHand hand, float age) {
        if (!(player instanceof LocalPlayer)) return;
        if (key == null) {
            if (aquaticorchestra$traced != null)
                aquaticorchestra$LOG.info("AquaticOrchestra auto pose clear: {} {}",aquaticorchestra$traced,aquaticorchestra$tracedHand);
            aquaticorchestra$traced=null;
            aquaticorchestra$tracedHand=null;
            return;
        }
        if (!key.equals(aquaticorchestra$traced) || hand!=aquaticorchestra$tracedHand) {
            aquaticorchestra$traced=key;
            aquaticorchestra$tracedHand=hand;
            aquaticorchestra$traceAt=age;
            aquaticorchestra$tracedMovement=false;
            aquaticorchestra$LOG.info("AquaticOrchestra auto pose start: {} {} age={} right=({},{},{}) left=({},{},{})",
                key,hand,age,rightArm.xRot,rightArm.yRot,rightArm.zRot,leftArm.xRot,leftArm.yRot,leftArm.zRot);
        } else if (!aquaticorchestra$tracedMovement && age-aquaticorchestra$traceAt >= 8f) {
            aquaticorchestra$tracedMovement=true;
            aquaticorchestra$LOG.info("AquaticOrchestra auto pose loop: {} {} age={} right=({},{},{}) left=({},{},{})",
                key,hand,age,rightArm.xRot,rightArm.yRot,rightArm.zRot,leftArm.xRot,leftArm.yRot,leftArm.zRot);
        }
    }

    @Unique
    private static float sin(float tick, float period) {
        return Mth.sin(tick * ((float) Math.PI * 2f / period));
    }

    @Unique
    private static float strike(float tick, float period) {
        float p = (tick % period) / period;
        float rise = Mth.clamp(p / .16f, 0f, 1f);
        float fall = Mth.clamp((.56f - p) / .40f, 0f, 1f);
        return rise * fall;
    }

    @Unique
    private static void aim(ModelPart arm, float x, float forward, float height, float blend) {
        float dx = x - arm.x;
        float dy = (24f - height) - arm.y;
        float dz = forward - arm.z;
        float horizontal = Mth.sqrt(dx * dx + dz * dz);
        if (horizontal < 1.0e-4f) return;
        float pitch = -(float) Math.atan2(horizontal, dy);
        float yaw = (float) Math.atan2(-dx, -dz);
        arm.xRot = angleLerp(arm.xRot, pitch, blend);
        arm.yRot = angleLerp(arm.yRot, yaw, blend);
        arm.zRot = angleLerp(arm.zRot, 0f, blend);
    }

    @Unique
    private static float angleLerp(float a, float b, float weight) {
        float diff = b - a;
        return a + weight * (float) Math.atan2(Math.sin(diff), Math.cos(diff));
    }
}
