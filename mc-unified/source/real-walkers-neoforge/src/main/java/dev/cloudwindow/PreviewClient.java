package dev.cloudwindow;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat.Mode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.MultiBufferSource.BufferSource;
import net.minecraft.client.renderer.RenderStateShard.WriteMaskStateShard;
import net.minecraft.client.renderer.RenderType.CompositeState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage;
import net.neoforged.neoforge.client.event.ScreenEvent.Render.Pre;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

@EventBusSubscriber(
   modid = "realwalkers",
   value = {Dist.CLIENT}
)
public final class PreviewClient {
   private static final boolean LEGACY_COVER = Boolean.getBoolean("nativecloud.legacyTransitionCover");
   private static Preview current;
   private static Preview recent;
   private static long lastOpen;
   private static long lastTargetDraw;
   private static long firstArrival;
   private static final ResourceLocation HEAVEN = ResourceLocation.fromNamespaceAndPath("angel_cloud_gate", "heaven");
   private static final RenderType MATERIAL = RenderType.create(
      "native_cloud_window_mesh",
      DefaultVertexFormat.POSITION_COLOR,
      Mode.TRIANGLES,
      262144,
      false,
      false,
      CompositeState.builder()
         .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
         .setCullState(RenderStateShard.NO_CULL)
         .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
         .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
         .createCompositeState(false)
   );
   private static final RenderType STENCIL_MASK = RenderType.create(
      "native_cloud_gate_stencil",
      DefaultVertexFormat.POSITION_COLOR,
      Mode.TRIANGLES,
      256,
      false,
      false,
      CompositeState.builder()
         .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
         .setCullState(RenderStateShard.NO_CULL)
         .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
         .setWriteMaskState(new WriteMaskStateShard(false, false))
         .createCompositeState(false)
   );
   private static final ByteBufferBuilder BYTES = new ByteBufferBuilder(262144);
   private static final BufferSource BUFFERS = MultiBufferSource.immediate(BYTES);
   private static final int[][] FACES = new int[][]{{0, 4, 6, 2}, {1, 3, 7, 5}, {0, 1, 5, 4}, {2, 6, 7, 3}, {0, 2, 3, 1}, {4, 5, 7, 6}};
   private static final float[] SHADE = new float[]{0.64F, 0.84F, 0.53F, 1.0F, 0.67F, 0.91F};

   static void receive(Preview var0) {
      current = var0.open() ? var0 : null;
      if (var0.open()) {
         recent = var0;
         lastOpen = System.nanoTime();
         firstArrival = 0L;
      } else if (recent != null && recent.pane().equals(var0.pane())) {
         lastOpen = System.nanoTime();
      }
   }

   @SubscribeEvent
   public static void hideBlankTransition(Pre var0) {
      Minecraft var1 = Minecraft.getInstance();
      if (LEGACY_COVER
         && var0.getScreen() instanceof ReceivingLevelScreen
         && var1.level != null
         && var1.player != null
         && recent != null
         && targetWorld(var1, recent)
         && System.nanoTime() - lastOpen <= 1150000000L) {
         if (System.nanoTime() - lastTargetDraw >= 250000000L) {
            drawReceivingScene(var0.getGuiGraphics(), var1);
         }

         var0.setCanceled(true);
      }
   }

   @SubscribeEvent
   public static void draw(RenderLevelStageEvent var0) {
      Minecraft var1 = Minecraft.getInstance();
      if (var0.getStage() == Stage.AFTER_ENTITIES
         && var1.level != null
         && var1.player != null
         && var1.player.getTeam() != null
         && var1.player.getTeam().getName().equals("angel")) {
         if (LEGACY_COVER && recent != null && targetWorld(var1, recent) && System.nanoTime() - lastOpen < 1200000000L) {
            long var2 = System.nanoTime();
            if (firstArrival == 0L) {
               firstArrival = var2;
            }

            if (var2 - firstArrival < 165000000L || var1.screen instanceof ReceivingLevelScreen) {
               drawWorldMesh(recent, NativeCloud.vec(var0.getCamera().getPosition()), targetBase(recent));
               lastTargetDraw = var2;
               return;
            }
         }

         if (current != null && !targetWorld(var1, current)) {
            BlockPos var23 = current.pane();
            WindowGeometry.V var3 = new WindowGeometry.V((double)var23.getX() + 0.5, (double)var23.getY() + 0.124, (double)var23.getZ() + 0.5);
            WindowGeometry.V var4 = NativeCloud.vec(var0.getCamera().getPosition());
            WindowGeometry.V var5 = var3.sub(var4);
            if (!(var5.dot(var5) > 256.0)) {
               double var6 = current.upward() ? -1.0 : 1.0;
               WindowGeometry.V var8 = targetBase(current).sub(new WindowGeometry.V(current.targetX(), current.targetY(), current.targetZ())).add(var3);
               if ((var4.y() - var3.y()) * var6 <= 0.0) {
                  if (Math.abs(var4.y() - var3.y()) < 0.85 && Math.abs(var4.x() - var3.x()) < 0.53 && Math.abs(var4.z() - var3.z()) < 0.53) {
                     drawWorldMesh(current, var4, var8);
                  }
               } else {
                  WindowGeometry.Opening var9 = new WindowGeometry.Opening(var3, current.upward() ? WindowGeometry.Face.DOWN : WindowGeometry.Face.UP, 1.0, 1.0);
                  Vec3 var10 = var1.player.getLookAngle();
                  if (!(var5.dot(new WindowGeometry.V(var10.x, var10.y, var10.z)) < 0.0)) {
                     DetachedDestination var11 = SceneClient.preparedFor(current);
                     if (var11 == null || !drawRealAperture(var0, var1, var11, var9, var4, var3, current)) {
                        VertexConsumer var12 = BUFFERS.getBuffer(MATERIAL);
                        quad(
                           var12,
                           List.of(var9.from(-0.5, -0.5, 0.0), var9.from(0.5, -0.5, 0.0), var9.from(0.5, 0.5, 0.0), var9.from(-0.5, 0.5, 0.0)),
                           var4,
                           -9397561
                        );
                        BUFFERS.endBatch(MATERIAL);
                        VertexConsumer var13 = BUFFERS.getBuffer(MATERIAL);
                        List var14 = WindowGeometry.planes(var4, var9);

                        for (Preview.Cell var16 : current.cells()) {
                           WindowGeometry.V var17 = var8.add(new WindowGeometry.V((double)var16.x(), (double)var16.y(), (double)var16.z()));
                           WindowGeometry.V[] var18 = new WindowGeometry.V[8];

                           for (int var19 = 0; var19 < 8; var19++) {
                              var18[var19] = var17.add(new WindowGeometry.V((double)(var19 & 1), (double)(var19 >> 1 & 1), (double)(var19 >> 2 & 1)));
                           }

                           for (int var24 = 0; var24 < 6; var24++) {
                              int[] var20 = FACES[var24];
                              List<WindowGeometry.V> var21 = WindowGeometry.clipToWindow(List.of(var18[var20[0]], var18[var20[1]], var18[var20[2]], var18[var20[3]]), var14);
                              if (var21.size() > 2) {
                                 List var22 = var21.stream().map(var4x -> {
                                    double var5x = (var3.y() - var4.y()) / (var4x.y() - var4.y());
                                    WindowGeometry.V var7 = var4.add(var4x.sub(var4).mul(var5x));
                                    return var7.add(new WindowGeometry.V(0.0, var6 * 0.002 / (1.0 + Math.abs(var4x.y() - var3.y())), 0.0));
                                 }).toList();
                                 quad(var13, var22, var4, shade(var16.color(), SHADE[var24]));
                              }
                           }
                        }

                        BUFFERS.endBatch(MATERIAL);
                     }
                  }
               }
            }
         }
      }
   }

   private static boolean drawRealAperture(
      RenderLevelStageEvent var0,
      Minecraft var1,
      DetachedDestination var2,
      WindowGeometry.Opening var3,
      WindowGeometry.V var4,
      WindowGeometry.V var5,
      Preview var6
   ) {
      RenderTarget var7 = var1.getMainRenderTarget();
      if (var7.isStencilEnabled() && GL11.glGetInteger(36006) == var7.frameBufferId && !GL11.glIsEnabled(2960)) {
         GL11.glEnable(2960);

         boolean var11;
         try {
            GL11.glStencilMask(128);
            GL11.glClearStencil(0);
            GL11.glClear(1024);
            GL11.glStencilFunc(519, 128, 128);
            GL11.glStencilOp(7680, 7680, 7681);
            VertexConsumer var8 = BUFFERS.getBuffer(STENCIL_MASK);
            quad(var8, List.of(var3.from(-0.5, -0.5, 0.0), var3.from(0.5, -0.5, 0.0), var3.from(0.5, 0.5, 0.0), var3.from(-0.5, 0.5, 0.0)), var4, -1);
            BUFFERS.endBatch(STENCIL_MASK);
            GL11.glStencilMask(0);
            GL11.glStencilFunc(514, 128, 128);
            GL11.glStencilOp(7680, 7680, 7680);
            double var9 = var6.upward() ? 127.125 : Math.ceil(var6.targetY()) + 0.125;
            var2.draw(var0, var5.x() - var6.targetX(), var5.y() - var9, var5.z() - var6.targetZ());
            var11 = true;
         } finally {
            GL11.glStencilMask(128);
            GL11.glClearStencil(0);
            GL11.glClear(1024);
            GL11.glStencilMask(255);
            GL11.glStencilFunc(519, 0, 255);
            GL11.glStencilOp(7680, 7680, 7680);
            GL11.glDisable(2960);
         }

         return var11;
      } else {
         return false;
      }
   }

   private static boolean targetWorld(Minecraft var0, Preview var1) {
      return var0.level != null && (var1.upward() ? var0.level.dimension().location().equals(HEAVEN) : var0.level.dimension() == Level.OVERWORLD);
   }

   private static WindowGeometry.V targetBase(Preview var0) {
      return new WindowGeometry.V(Math.floor(var0.targetX()), Math.floor(var0.targetY()), Math.floor(var0.targetZ()));
   }

   private static void drawWorldMesh(Preview var0, WindowGeometry.V var1, WindowGeometry.V var2) {
      VertexConsumer var3 = BUFFERS.getBuffer(MATERIAL);

      for (Preview.Cell var5 : var0.cells()) {
         WindowGeometry.V var6 = var2.add(new WindowGeometry.V((double)var5.x(), (double)var5.y(), (double)var5.z()));
         WindowGeometry.V[] var7 = new WindowGeometry.V[8];

         for (int var8 = 0; var8 < 8; var8++) {
            var7[var8] = var6.add(new WindowGeometry.V((double)(var8 & 1), (double)(var8 >> 1 & 1), (double)(var8 >> 2 & 1)));
         }

         for (int var10 = 0; var10 < 6; var10++) {
            int[] var9 = FACES[var10];
            quad(var3, List.of(var7[var9[0]], var7[var9[1]], var7[var9[2]], var7[var9[3]]), var1, shade(var5.color(), SHADE[var10]));
         }
      }

      BUFFERS.endBatch(MATERIAL);
   }

   private static void drawReceivingScene(GuiGraphics var0, Minecraft var1) {
      int var2 = var0.guiWidth();
      int var3 = var0.guiHeight();
      var0.fill(0, 0, var2, var3, -6307348);
      Camera var4 = var1.gameRenderer.getMainCamera();
      WindowGeometry.V var5 = NativeCloud.vec(var4.getPosition());
      if (Math.abs(var5.y() - recent.targetY()) > 8.0) {
         var5 = NativeCloud.vec(var1.player.getEyePosition());
      }

      WindowGeometry.V var6 = NativeCloud.vec(var1.player.getViewVector(1.0F));
      WindowGeometry.V var7 = var6.cross(new WindowGeometry.V(0.0, 1.0, 0.0));
      double var8 = Math.sqrt(var7.dot(var7));
      if (!(var8 < 1.0E-5)) {
         WindowGeometry.V var10 = var7.mul(1.0 / var8);
         WindowGeometry.V var11 = var10.cross(var6);
         double var12 = (double)var3 / (2.0 * Math.tan(Math.toRadians((double)((Integer)var1.options.fov().get()).intValue()) / 2.0));
         ArrayList<PreviewClient.ScreenFace> var14 = new ArrayList<>();

         for (Preview.Cell var16 : recent.cells()) {
            WindowGeometry.V var17 = targetBase(recent).add(new WindowGeometry.V((double)var16.x(), (double)var16.y(), (double)var16.z()));
            WindowGeometry.V[] var18 = new WindowGeometry.V[8];

            for (int var19 = 0; var19 < 8; var19++) {
               var18[var19] = var17.add(new WindowGeometry.V((double)(var19 & 1), (double)(var19 >> 1 & 1), (double)(var19 >> 2 & 1)));
            }

            for (int var36 = 0; var36 < 6; var36++) {
               float[] var20 = new float[4];
               float[] var21 = new float[4];
               double var22 = 0.0;
               boolean var24 = true;

               for (int var25 = 0; var25 < 4; var25++) {
                  WindowGeometry.V var26 = var18[FACES[var36][var25]].sub(var5);
                  double var27 = var26.dot(var6);
                  if (var27 < 0.08) {
                     var24 = false;
                     break;
                  }

                  var20[var25] = (float)((double)var2 * 0.5 + var26.dot(var10) * var12 / var27);
                  var21[var25] = (float)((double)var3 * 0.5 - var26.dot(var11) * var12 / var27);
                  var22 += var27;
               }

               if (var24) {
                  var14.add(new PreviewClient.ScreenFace(var20, var21, var22 * 0.25, shade(var16.color(), SHADE[var36])));
               }
            }
         }

         var14.sort(Comparator.comparingDouble(PreviewClient.ScreenFace::depth).reversed());
         Matrix4f var32 = var0.pose().last().pose();
         Tesselator var33 = Tesselator.getInstance();
         if (!var14.isEmpty()) {
            BufferBuilder var34 = var33.begin(Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

            for (PreviewClient.ScreenFace var37 : var14) {
               for (int var23 : new int[]{0, 1, 2, 0, 2, 3}) {
                  var34.addVertex(var32, var37.x()[var23], var37.y()[var23], 1.0F).setColor(var37.color());
               }
            }

            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.disableDepthTest();
            RenderSystem.disableCull();

            try {
               BufferUploader.drawWithShader(var34.buildOrThrow());
            } finally {
               RenderSystem.enableDepthTest();
               RenderSystem.enableCull();
            }
         }
      }
   }

   private static int shade(int var0, float var1) {
      return 0xFF000000 | (int)((float)(var0 >>> 16 & 0xFF) * var1) << 16 | (int)((float)(var0 >>> 8 & 0xFF) * var1) << 8 | (int)((float)(var0 & 0xFF) * var1);
   }

   private static void quad(VertexConsumer var0, List<WindowGeometry.V> var1, WindowGeometry.V var2, int var3) {
      if (var1.size() >= 3) {
         for (int var4 = 1; var4 < var1.size() - 1; var4++) {
            vert(var0, (WindowGeometry.V)var1.getFirst(), var2, var3);
            vert(var0, (WindowGeometry.V)var1.get(var4), var2, var3);
            vert(var0, (WindowGeometry.V)var1.get(var4 + 1), var2, var3);
         }
      }
   }

   private static void vert(VertexConsumer var0, WindowGeometry.V var1, WindowGeometry.V var2, int var3) {
      WindowGeometry.V var4 = var1.sub(var2);
      var0.addVertex((float)var4.x(), (float)var4.y(), (float)var4.z()).setColor(var3);
   }

   private static record ScreenFace(float[] x, float[] y, double depth, int color) {
   }
}
