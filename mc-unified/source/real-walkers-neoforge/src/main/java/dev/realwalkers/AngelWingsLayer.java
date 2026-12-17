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
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;

final class AngelWingsLayer<E extends LivingEntity, M extends HumanoidModel<E>> extends RenderLayer<E, M> {
   private static final RenderType MATERIAL = RenderType.entitySolid(ProceduralVertexColor.WHITE);
   private final Map<E, AngelWingsLayer.Motion> motion = new WeakHashMap<>();
   private final java.util.Set<Integer> witnessed = new java.util.HashSet<>();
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
         // WalkerPlayerView wraps an actual ranked NPC, not a player scoreboard entry.
         // Fresh Angel origins have an actual faction team before any explicit rank is awarded.
         if (var4 instanceof AbstractClientPlayer var24 && !(var4 instanceof WalkerPlayerView)
             && !AngelPlayerRanks.angelForm(var24)
             && !(angelgate.Gate.angel(var24) && !RobotBody.active(var24) && PlayerNightmareState.rank(var24)==0)) {
            return;
         }

         if (!(var4 instanceof AbstractClientPlayer var25) || var25 != Minecraft.getInstance().player) {
            AngelHaloLight.touch(var4, var7);
         }

         var1.pushPose();
         var1.translate(0.0, -0.18, 0.0);
         IsolatedHaloAnchor.draw(var11, var8, var1, var2);
         var1.popPose();
         AngelWingsLayer.Bone[] var26 = AngelWingsLayer.Geometry.BONES;
         if (var26.length != 0) {
            if(Boolean.getBoolean("godone.qa.angelLesson")&&this.witnessed.add(var4.getId()))
               System.out.println("ANGEL_WINGS_RENDER native actor="+var4.getName().getString()+" wings="+var11+" bones="+var26.length);
            boolean var27 = var4.isFallFlying()
               || var4 instanceof AbstractClientPlayer var28 && var28.getAbilities().flying
               || (var4 instanceof Walker || var4 instanceof WalkerPlayerView) && !var4.onGround() && !var4.isInWater();
            AngelWingsLayer.Motion var29 = this.motion.computeIfAbsent((E)var4, var0 -> new AngelWingsLayer.Motion());
            float var15 = var29.get(var8, var27);
            WingMotion var16 = var29.overlay;
            boolean var17 = !var4.onGround() && !var4.isInWater() && !var4.isPassenger() && !var27;
            float var18 = WingCombatSignal.strength(var4, var7);
            var16.update(var8, var6, var4.isCrouching(), var18, var17, var4.yBodyRot);
            float var19 = WingIdle.phase(var8, var4.getId());
            float var20 = (var8 / 20.0F + (float)Math.floorMod(var4.getId(), 19) * 0.041F) % 0.91F;
            ProceduralVertexColor.prepare();
            VertexConsumer var21 = var2.getBuffer(MATERIAL);
            var1.pushPose();
            ((HumanoidModel)this.getParentModel()).body.translateAndRotate(var1);
            var1.translate(0.0, 0.0, (double)var16.backClearance(var15));
            IsolatedHaloAnchor.wingPose(var1, var4, var5, var6, var15);
            var1.translate(0.0, 1.5, -0.055);
            var1.scale(0.75F, -0.75F, -0.75F);

            for (int var22 = 0; var22 < var26.length; var22++) {
               AngelWingsLayer.Bone var23 = var26[var22];
               if (var23.parent < 0 && var23.wing >= 0 && var23.wing < var11) {
                  this.draw(var22, var26, var1, var21, var3, var15, var20, var16, var19, var5, var23.wing);
               }
            }

            var1.popPose();
            var1.pushPose();
            ((HumanoidModel)this.getParentModel()).head.translateAndRotate(var1);
            var1.translate(0.0, 1.5, 0.0);
            var1.scale(0.75F, -0.75F, -0.75F);

            for (int var30 = 0; var30 < var26.length; var30++) {
               if (var26[var30].wing < 0) {
               }
            }

            var1.popPose();
         }
      }
   }

   private void draw(
      int var1,
      AngelWingsLayer.Bone[] var2,
      PoseStack var3,
      VertexConsumer var4,
      int var5,
      float var6,
      float var7,
      WingMotion var8,
      float var9,
      float var10,
      int var11
   ) {
      AngelWingsLayer.Bone var12 = var2[var1];
      var3.pushPose();
      boolean var13 = var12.parent < 0;
      var3.translate(var12.x + (var13 ? WingMotion.side(var11) * var8.outwardClearance() : 0.0F), var12.y, var12.z);
      if (var12.fold.length != 0) {
         sample(var12.fold, 1.24F, this.q);
         if (var6 > 0.0F) {
            sample(var12.beat, var7, this.scratch);
            this.q.slerp(this.scratch, var6);
         }

         this.q.rotateY(var8.sweep(var9, var10, var6, var11, var13)).rotateZ(var8.lift(var9, var10, var6, var11, var13));
         var3.mulPose(this.q);
      }

      Pose var14 = var3.last();

      for (AngelWingsLayer.Face var18 : var12.faces) {
         for (byte var19 = 0; var19 < 12; var19 = (byte)(var19 + 3)) {
            var4.addVertex(var14, (float)var18.coords[var19] / 256.0F, (float)var18.coords[var19 + 1] / 256.0F, (float)var18.coords[var19 + 2] / 256.0F)
               .setColor(var18.color)
               .setUv(0.5F, 0.5F)
               .setOverlay(OverlayTexture.NO_OVERLAY)
               .setLight(var5)
               .setNormal(var14, (float)var18.nx, (float)var18.ny, (float)var18.nz);
         }
      }

      for (int var20 = 0; var20 < var2.length; var20++) {
         if (var2[var20].parent == var1) {
            this.draw(var20, var2, var3, var4, var5, var6, var7, var8, var9, var10, var11);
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
         AngelWingsLayer.Bone[] var0;
         try (InputStream var1 = AngelWingsLayer.class.getResourceAsStream("/assets/realwalkers/models/angel_wings.bin.gz")) {
            if (var1 == null) {
               LogUtils.getLogger().warn("Approved Angel mesh is not installed; no replacement geometry will be displayed.");
               return new AngelWingsLayer.Bone[0];
            }

            try (DataInputStream var2 = new DataInputStream(new BufferedInputStream(new GZIPInputStream(var1)))) {
               if (var2.readInt() != 1398227253) {
                  throw new IOException("unexpected model format");
               }

               AngelWingsLayer.Bone[] var3 = new AngelWingsLayer.Bone[var2.readUnsignedShort()];
               int var4 = 0;

               for (int var5 = 0; var5 < var3.length; var5++) {
                  byte var6 = var2.readByte();
                  byte var7 = var2.readByte();
                  float var8 = var2.readFloat();
                  float var9 = var2.readFloat();
                  float var10 = var2.readFloat();
                  AngelWingsLayer.Key[] var11 = keys(var2);
                  AngelWingsLayer.Key[] var12 = keys(var2);
                  AngelWingsLayer.Face[] var13 = new AngelWingsLayer.Face[var2.readUnsignedShort()];

                  for (int var14 = 0; var14 < var13.length; var14++) {
                     int var15 = var2.readInt();
                     byte var16 = var2.readByte();
                     byte var17 = var2.readByte();
                     byte var18 = var2.readByte();
                     short[] var19 = new short[12];

                     for (int var20 = 0; var20 < 12; var20++) {
                        var19[var20] = var2.readShort();
                     }

                     var13[var14] = new AngelWingsLayer.Face(var15, var16, var17, var18, var19);
                  }

                  var3[var5] = new AngelWingsLayer.Bone(var6, var7, var8, var9, var10, var11, var12, var13);
                  var4 += var13.length;
               }

               LogUtils.getLogger().info("ANGEL_WINGS V5 loaded {} nodes {} quads", var3.length, var4);
               var0 = var3;
            }
         }

         return var0;
      } catch (IOException var25) {
         LogUtils.getLogger().error("Cannot load the bundled V5 angel wings", var25);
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
