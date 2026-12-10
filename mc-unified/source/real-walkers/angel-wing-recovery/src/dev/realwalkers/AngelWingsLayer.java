package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.logging.LogUtils;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;

final class AngelWingsLayer<E extends LivingEntity, M extends HumanoidModel<E>> extends RenderLayer<E, M> {
   private static final RenderType MATERIAL = RenderType.entitySolid(
      ResourceLocation.fromNamespaceAndPath("realwalkers", "textures/entity/angel_wing_palette.png")
   );
   private final Map<E, AngelWingsLayer.Motion> motion = new WeakHashMap<>();
   private final Quaternionf q = new Quaternionf();
   private final Quaternionf scratch = new Quaternionf();

   AngelWingsLayer(RenderLayerParent<E, M> var1) {
      super(var1);
   }

   public void render(PoseStack var1, MultiBufferSource var2, int var3, E var4, float var5, float var6, float var7, float var8, float var9, float var10) {
      int var11 = var4 instanceof WalkerPlayerView var14
         ? var14.angelWings()
         : (var4 instanceof Walker var13 ? var13.angelWings() : (var4 instanceof AbstractClientPlayer var12 ? AngelPlayerRanks.wings(var12) : 0));
      if (var11 != 0 && !var4.isInvisible() && !var4.isSpectator()) {
         if(var4 instanceof AbstractClientPlayer player && !AngelPlayerRanks.angelForm(player))return;
         if(!(var4 instanceof AbstractClientPlayer player) || player!=net.minecraft.client.Minecraft.getInstance().player)
            AngelHaloLight.touch(var4,var7);
         var1.pushPose();
         var1.translate(0, -.18, 0);
         IsolatedHaloAnchor.draw(var11, var8, var1, var2);
         var1.popPose();
         AngelWingsLayer.Bone[] var19 = AngelWingsLayer.Geometry.BONES;
         if (var19.length != 0) {
            boolean var20 = var4.isFallFlying()
               || var4 instanceof AbstractClientPlayer var21 && var21.getAbilities().flying
               || (var4 instanceof Walker || var4 instanceof WalkerPlayerView) && !var4.onGround() && !var4.isInWater();
            AngelWingsLayer.Motion actorMotion = this.motion.computeIfAbsent(var4, ignored -> new AngelWingsLayer.Motion());
            float var22 = actorMotion.get(var8, var20);
            var actor = actorMotion.overlay;
            boolean jumping = !var4.onGround() && !var4.isInWater() && !var4.isPassenger() && !var20;
            float strike = WingCombatSignal.strength(var4,var7);
            actor.update(var8, var6, var4.isCrouching(), strike, jumping, var4.yBodyRot);
            float idlePhase = WingIdle.phase(var8, var4.getId());
            float var15 = (var8 / 20.0F + (float)Math.floorMod(var4.getId(), 19) * 0.041F) % 0.91F;
            VertexConsumer var16 = var2.getBuffer(MATERIAL);
            var1.pushPose();
            ((HumanoidModel)this.getParentModel()).body.translateAndRotate(var1);
            // Offset behind the chest/arm sweep before the local rig is flipped.
            var1.translate(0.0, 0.0, actor.backClearance(var22));
            IsolatedHaloAnchor.wingPose(var1, var4, var5, var6, var22);
            var1.translate(0.0, 1.5, -0.055);
            var1.scale(0.75F, -0.75F, -0.75F);

            for (int var17 = 0; var17 < var19.length; var17++) {
               AngelWingsLayer.Bone var18 = var19[var17];
               if (var18.parent < 0 && var18.wing >= 0 && var18.wing < var11) {
                  this.draw(var17, var19, var1, var16, var3, var22, var15, actor, idlePhase, var5, var18.wing);
               }
            }

            var1.popPose();
            var1.pushPose();
            ((HumanoidModel)this.getParentModel()).head.translateAndRotate(var1);
            var1.translate(0.0, 1.5, 0.0);
            var1.scale(0.75F, -0.75F, -0.75F);

            for (int var23 = 0; var23 < var19.length; var23++) {
               if (var19[var23].wing < 0) {
                  ;
               }
            }

            var1.popPose();
         }
      }
   }

   private void draw(int var1, AngelWingsLayer.Bone[] var2, PoseStack var3, VertexConsumer var4, int var5, float var6, float var7, WingMotion actor, float idlePhase, float gait, int wing) {
      AngelWingsLayer.Bone var8 = var2[var1];
      var3.pushPose();
      boolean root=var8.parent<0;
      var3.translate(var8.x + (root ? WingMotion.side(wing)*actor.outwardClearance() : 0), var8.y, var8.z);
      if (var8.fold.length != 0) {
         sample(var8.fold, 1.24F, this.q);
         if (var6 > 0.0F) {
            sample(var8.beat, var7, this.scratch);
            this.q.slerp(this.scratch, var6);
         }

         this.q.rotateY(actor.sweep(idlePhase,gait,var6,wing,root)).rotateZ(actor.lift(idlePhase,gait,var6,wing,root));
         var3.mulPose(this.q);
      }

      Pose var9 = var3.last();

      for (AngelWingsLayer.Face var13 : var8.faces) {
         for (byte var14 = 0; var14 < 12; var14 += 3) {
            var4.addVertex(var9, (float)var13.coords[var14] / 256.0F, (float)var13.coords[var14 + 1] / 256.0F, (float)var13.coords[var14 + 2] / 256.0F)
               .setColor(var13.color)
               .setUv(0.5F, 0.5F)
               .setOverlay(OverlayTexture.NO_OVERLAY)
               .setLight(var5)
               .setNormal(var9, (float)var13.nx, (float)var13.ny, (float)var13.nz);
         }
      }

      for (int var15 = 0; var15 < var2.length; var15++) {
         if (var2[var15].parent == var1) {
            this.draw(var15, var2, var3, var4, var5, var6, var7, actor, idlePhase, gait, wing);
         }
      }

      var3.popPose();
   }

   private static void sample(AngelWingsLayer.Key[] var0, float var1, Quaternionf var2) {
      if (var1 <= var0[0].t) {
         var2.set(var0[0].q);
      } else {
         int var3 = 1;

         while (var3 < var0.length && var1 > var0[var3].t) {
            var3++;
         }

         if (var3 == var0.length) {
            var2.set(var0[var3 - 1].q);
         } else {
            AngelWingsLayer.Key var4 = var0[var3 - 1];
            AngelWingsLayer.Key var5 = var0[var3];
            var2.set(var4.q).slerp(var5.q, (var1 - var4.t) / (var5.t - var4.t));
         }
      }
   }

   private static AngelWingsLayer.Key[] keys(DataInputStream var0) throws IOException {
      AngelWingsLayer.Key[] var1 = new AngelWingsLayer.Key[var0.readUnsignedShort()];

      for (int var2 = 0; var2 < var1.length; var2++) {
         var1[var2] = new AngelWingsLayer.Key(
            var0.readFloat(), new Quaternionf(var0.readFloat(), var0.readFloat(), var0.readFloat(), var0.readFloat()).normalize()
         );
      }

      return var1;
   }

   private static AngelWingsLayer.Bone[] load() {
      try {
         AngelWingsLayer.Bone[] var25;
         try (InputStream var0 = AngelWingsLayer.class.getResourceAsStream("/assets/realwalkers/models/angel_wings.bin.gz")) {
            if (var0 == null) {
               throw new IOException("missing bundled model");
            }

            try (DataInputStream var1 = new DataInputStream(new BufferedInputStream(new GZIPInputStream(var0)))) {
               if (var1.readInt() != 1398227253) {
                  throw new IOException("unexpected model format");
               }

               AngelWingsLayer.Bone[] var2 = new AngelWingsLayer.Bone[var1.readUnsignedShort()];
               int var3 = 0;

               for (int var4 = 0; var4 < var2.length; var4++) {
                  byte var5 = var1.readByte();
                  byte var6 = var1.readByte();
                  float var7 = var1.readFloat();
                  float var8 = var1.readFloat();
                  float var9 = var1.readFloat();
                  AngelWingsLayer.Key[] var10 = keys(var1);
                  AngelWingsLayer.Key[] var11 = keys(var1);
                  AngelWingsLayer.Face[] var12 = new AngelWingsLayer.Face[var1.readUnsignedShort()];

                  for (int var13 = 0; var13 < var12.length; var13++) {
                     int var14 = var1.readInt();
                     byte var15 = var1.readByte();
                     byte var16 = var1.readByte();
                     byte var17 = var1.readByte();
                     short[] var18 = new short[12];

                     for (int var19 = 0; var19 < 12; var19++) {
                        var18[var19] = var1.readShort();
                     }

                     var12[var13] = new AngelWingsLayer.Face(var14, var15, var16, var17, var18);
                  }

                  var2[var4] = new AngelWingsLayer.Bone(var5, var6, var7, var8, var9, var10, var11, var12);
                  var3 += var12.length;
               }

               LogUtils.getLogger().info("ANGEL_WINGS V5 loaded {} nodes {} quads", var2.length, var3);
               var25 = var2;
            }
         }

         return var25;
      } catch (IOException var24) {
         LogUtils.getLogger().error("Cannot load the bundled V5 angel wings", var24);
         return new AngelWingsLayer.Bone[0];
      }
   }

   private static record Bone(
      int parent, int wing, float x, float y, float z, AngelWingsLayer.Key[] fold, AngelWingsLayer.Key[] beat, AngelWingsLayer.Face[] faces
   ) {
   }

   private static record Face(int color, byte nx, byte ny, byte nz, short[] coords) {
   }

   private static final class Geometry {
      static final AngelWingsLayer.Bone[] BONES = AngelWingsLayer.load();
   }

   private static record Key(float t, Quaternionf q) {
   }

   private static final class Motion {
      final WingMotion overlay = new WingMotion();
      float from;
      float last;
      float blend;
      boolean flying;

      float get(float var1, boolean var2) {
         if (var2 != this.flying) {
            this.from = this.blend;
            this.last = var1;
            this.flying = var2;
         }

         float var3 = Math.max(0.0F, Math.min(1.0F, (var1 - this.last) / 8.0F));
         return this.blend = this.from + ((float)(this.flying ? 1 : 0) - this.from) * var3 * var3 * (3.0F - 2.0F * var3);
      }
   }
}
