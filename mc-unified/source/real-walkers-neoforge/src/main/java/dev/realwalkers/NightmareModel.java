package dev.realwalkers;

import bmc_re.better_mob_combat.api.MobAnimationAccess;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.logging.LogUtils;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import strm.touchnmotion.compat.ShadowPass;
import strm.touchnmotion.footgrounding.compat.FootGrounding;

final class NightmareModel<T extends LivingEntity> extends PlayerModel<T> {
   private static final RenderType SHADE = RenderType.entityTranslucentCull(
      ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/undead/recovery_white.png")
   );
   private static final boolean MOB_COMBAT = ModList.get().isLoaded("better_mob_combat_reimagined");
   private static final boolean TOUCH = ModList.get().isLoaded("touch_n_motion");
   private final ModelPart[] bones;
   private final ModelPart[] shells;
   private Walker footActor;
   private PartPose originalLeft;
   private PartPose originalRight;
   private final NightmareMesh mesh;
   private final Function<String, ModelPart> touchBones = this::touchBone;
   private final float[][] rest;
   private int lod;
   private boolean combat;
   private float clock;
   private float phase;
   private final Matrix4f torso = new Matrix4f();
   private final Matrix4f joint = new Matrix4f();
   private final Vector3f a = new Vector3f();
   private final Vector3f b = new Vector3f();
   private final Vector3f n = new Vector3f();
   private static final float[][] COLOR = new float[][]{
      {0.91F, 0.87F, 1.0F, 0.83F},
      {0.98F, 0.92F, 1.0F, 0.61F},
      {0.36F, 0.15F, 0.54F, 0.63F},
      {0.13F, 0.069F, 0.2F, 0.89F},
      {0.047F, 0.029F, 0.072F, 0.99F},
      {0.51F, 0.22F, 0.78F, 0.93F},
      {0.15F, 0.076F, 0.24F, 0.73F}
   };

   void beginWalker(Walker var1) {
      this.footActor = var1;
   }

   void endWalker() {
      if (this.originalLeft != null) {
         this.leftLeg.loadPose(this.originalLeft);
         this.rightLeg.loadPose(this.originalRight);
         this.originalLeft = null;
         this.originalRight = null;
      }

      this.footActor = null;
   }

   private void groundFeet(PoseStack var1) {
      if (TOUCH && this.footActor != null && !this.combat && this.lod != 2 && this.originalLeft == null) {
         NightmareModel.FootBridge.apply(this, this.footActor, var1);
      }
   }

   private ModelPart touchBone(String var1) {
      return switch (var1) {
         case "head" -> this.head;
         case "body" -> this.body;
         case "right_arm" -> this.rightArm;
         case "left_arm" -> this.leftArm;
         case "right_leg" -> this.rightLeg;
         case "left_leg" -> this.leftLeg;
         default -> null;
      };
   }

   Function<String, ModelPart> touchParts() {
      return this.touchBones;
   }

   NightmareModel(ModelPart var1, boolean var2) {
      super(var1, var2);
      this.bones = new ModelPart[]{this.head, this.body, this.rightArm, this.leftArm, this.rightLeg, this.leftLeg};
      this.shells = new ModelPart[]{this.hat, this.jacket, this.rightSleeve, this.leftSleeve, this.rightPants, this.leftPants};
      this.mesh = var2 ? NightmareMesh.SLIM : NightmareMesh.WIDE;
      float var3 = var2 ? 2.5F : 2.0F;
      this.rest = new float[][]{
         {0.0F, 0.0F, 0.0F},
         {0.0F, 0.0F, 0.0F},
         {-0.3125F, var3 / 16.0F, 0.0F},
         {0.3125F, var3 / 16.0F, 0.0F},
         {-0.11875F, 0.75F, 0.0F},
         {0.11875F, 0.75F, 0.0F}
      };
   }

   public void setupAnim(T var1, float var2, float var3, float var4, float var5, float var6) {
      super.setupAnim(var1, var2, var3, var4, var5, var6);
      this.sample((T)var1, var3, var4);
   }

   void sample(T var1, float var2, float var3) {
      Entity var4 = Minecraft.getInstance().cameraEntity;
      double var5 = var4 == null ? 0.0 : var4.distanceToSqr(var1);
      this.lod = var5 > 484.0 ? 2 : (var5 > 121.0 ? 1 : 0);
      this.combat = WingCombatSignal.strength(var1, Math.clamp(var3 - (float)var1.tickCount, 0.0F, 1.0F)) > 0.05F
         || MOB_COMBAT && NightmareModel.Mob.attacking(var1);
      this.clock = var3;
      this.phase = (float)(var1.getUUID().hashCode() & 0xFF) * 0.025F;
   }

   void readFinalPose(PlayerModel<?> var1) {
      ModelPart[] var2 = new ModelPart[]{var1.head, var1.body, var1.rightArm, var1.leftArm, var1.rightLeg, var1.leftLeg};
      ModelPart[] var3 = new ModelPart[]{var1.hat, var1.jacket, var1.rightSleeve, var1.leftSleeve, var1.rightPants, var1.leftPants};

      for (int var4 = 0; var4 < 6; var4++) {
         this.bones[var4].copyFrom(var2[var4]);
         this.bones[var4].visible = var2[var4].visible;
         this.shells[var4].visible = var3[var4].visible;
      }
   }

   public void renderToBuffer(PoseStack var1, VertexConsumer var2, int var3, int var4, int var5) {
      this.groundFeet(var1);

      for (NightmareMesh.Batch var7 : this.mesh.skin) {
         ModelPart var8 = this.bones[var7.bone()];
         if (var8.visible && (var7.material() != 1 || this.shells[var7.bone()].visible)) {
            var1.pushPose();
            var8.translateAndRotate(var1);
            this.emit(var7, var1, var2, var3, var4);
            var1.popPose();
         }
      }
   }

   void shadows(PoseStack var1, MultiBufferSource var2, int var3) {
      VertexConsumer var4 = var2.getBuffer(SHADE);
      int var5 = Math.max(var3, 9437328);
      var1.pushPose();
      this.bones[1].translateAndRotate(var1);
      this.torso.set(var1.last().pose());
      var1.popPose();

      for (NightmareMesh.Batch var7 : this.mesh.shadows(this.lod)) {
         int var8 = var7.material();
         int var9 = var7.bone();
         ModelPart var10 = this.bones[var9];
         if (var10.visible) {
            var1.pushPose();
            var10.translateAndRotate(var1);
            if (var8 == 6) {
               this.emitLink(var7, var1, var4, var5);
            } else {
               this.emit(var7, var1, var4, var5, OverlayTexture.NO_OVERLAY);
            }

            var1.popPose();
         }
      }
   }

   private void emit(NightmareMesh.Batch var1, PoseStack var2, VertexConsumer var3, int var4, int var5) {
      Pose var6 = var2.last();
      float[] var7 = var1.quads();
      int var8 = var1.material();
      float[] var9 = COLOR[var8];
      float var10 = this.handSway(var1);
      boolean var11 = var8 == 3 && var1.bone() == 0;

      for (byte var12 = 0; var12 < var7.length; var12 += 23) {
         for (int var13 = var12 + 3; var13 < var12 + 23; var13 += 5) {
            var3.addVertex(
                  var6,
                  var11 ? var7[var13] * 1.19F : var7[var13],
                  var11 ? (var7[var13 + 1] + 0.22F) * 1.11F - 0.22F + var10 : var7[var13 + 1] + var10,
                  var11 ? var7[var13 + 2] + 0.012F : var7[var13 + 2]
               )
               .setColor(var9[0], var9[1], var9[2], var9[3] * (var8 == 3 ? var7[var13 + 4] : 1.0F))
               .setUv(var8 < 2 ? var7[var13 + 3] : 0.5F, var8 < 2 ? var7[var13 + 4] : 0.5F)
               .setOverlay(var5)
               .setLight(var4)
               .setNormal(var6, var7[var12], var7[var12 + 1], var7[var12 + 2]);
         }
      }
   }

   private float handSway(NightmareMesh.Batch var1) {
      return var1.material() == 3 && !this.combat ? 0.0045F * (float)Math.sin((double)(this.clock * 0.145F + this.phase + (float)var1.hand() * 0.9F)) : 0.0F;
   }

   private void emitLink(NightmareMesh.Batch var1, PoseStack var2, VertexConsumer var3, int var4) {
      Pose var5 = var2.last();
      this.joint.set(var5.pose());
      float[] var6 = var1.quads();
      float[] var7 = this.rest[var1.bone()];
      float var8 = (float)var1.link() * 0.1F;
      float[] var9 = COLOR[6];

      for (byte var10 = 0; var10 < var6.length; var10 += 23) {
         var5.normal().transform(var6[var10], var6[var10 + 1], var6[var10 + 2], this.n);

         for (int var11 = var10 + 3; var11 < var10 + 23; var11 += 5) {
            this.torso.transformPosition(var6[var11] + var7[0], var6[var11 + 1] + var7[1], var6[var11 + 2], this.a);
            this.joint.transformPosition(var6[var11], var6[var11 + 1], var6[var11 + 2], this.b);
            this.a.lerp(this.b, var8);
            var3.addVertex(this.a.x, this.a.y, this.a.z)
               .setColor(var9[0], var9[1], var9[2], var9[3])
               .setUv(0.5F, 0.5F)
               .setOverlay(OverlayTexture.NO_OVERLAY)
               .setLight(var4)
               .setNormal(this.n.x, this.n.y, this.n.z);
         }
      }
   }

   private static final class FootBridge {
      private static final boolean TRACE = Boolean.getBoolean("realwalkers.traceNightmareNpcFeet");
      private static final Map<UUID, NightmareModel.FootBridge.Proxy> VIEWS = new LinkedHashMap<UUID, NightmareModel.FootBridge.Proxy>(32, 0.75F, true) {
         @Override
         protected boolean removeEldestEntry(Entry<UUID, NightmareModel.FootBridge.Proxy> var1) {
            return this.size() > 96;
         }
      };
      private static ClientLevel scene;
      private static long lastTraceNs;

      static void apply(NightmareModel<?> var0, Walker var1, PoseStack var2) {
         if (var1.level() instanceof ClientLevel var3 && !ShadowPass.drawing()) {
            if (scene != var3) {
               VIEWS.clear();
               scene = var3;
            }

            UUID var10 = var1.getUUID();
            NightmareModel.FootBridge.Proxy var5 = VIEWS.get(var10);
            if (var5 == null || var5.id() != var1.getId()) {
               var5 = new NightmareModel.FootBridge.Proxy(new WalkerPlayerView(var3, var1), var1.getId());
               VIEWS.put(var10, var5);
            }

            WalkerPlayerView var6 = var5.view();
            var6.prepare(var1);
            if (!WalkerPlayerView.backsTrackedWalker(var6)) {
               return;
            }

            var0.originalLeft = var0.leftLeg.storePose();
            var0.originalRight = var0.rightLeg.storePose();
            Function var7 = var0.touchParts();
            FootGrounding.recordAnimated(var10, var7);
            FootGrounding.modelPose(var6, var2);
            FootGrounding.apply(var10, var1x -> !"left_leg".equals(var1x) && !"right_leg".equals(var1x) ? null : (ModelPart)var7.apply(var1x));
            if (TRACE && System.nanoTime() - lastTraceNs > 300000000L) {
               lastTraceNs = System.nanoTime();
               PartPose var8 = var0.originalLeft;
               PartPose var9 = var0.originalRight;
               LogUtils.getLogger()
                  .info(
                     "Real Walkers Nightmare foot contact: id={} x={} y={} onGround={} leftY={} rightY={} leftPitch={} rightPitch={}",
                     new Object[]{
                        var10,
                        var1.getX(),
                        var1.getY(),
                        var1.onGround(),
                        var0.leftLeg.y - var8.y,
                        var0.rightLeg.y - var9.y,
                        var0.leftLeg.xRot - var8.xRot,
                        var0.rightLeg.xRot - var9.xRot
                     }
                  );
            }

            return;
         }
      }

      private static record Proxy(WalkerPlayerView view, int id) {
      }
   }

   private static final class Mob {
      static boolean attacking(LivingEntity var0) {
         if (var0 instanceof MobAnimationAccess var1 && var1.bmc$isAttackAnimationActive()) {
            return true;
         }

         return false;
      }
   }
}
