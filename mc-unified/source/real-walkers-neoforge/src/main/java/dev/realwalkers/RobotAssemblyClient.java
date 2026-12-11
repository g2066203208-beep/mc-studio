package dev.realwalkers;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.InputConstants.Type;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin.Model;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent.Post;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@EventBusSubscriber(
   modid = "realwalkers",
   value = {Dist.CLIENT}
)
public final class RobotAssemblyClient {
   static final KeyMapping KEY = new KeyMapping("key.realwalkers.robot_assembly", Type.KEYSYM, 78, "key.categories.realwalkers");

   private RobotAssemblyClient() {
   }

   @SubscribeEvent
   public static void keys(RegisterKeyMappingsEvent var0) {
      var0.register(KEY);
   }

   @SubscribeEvent
   public static void tick(Post var0) {
      Minecraft var1 = Minecraft.getInstance();
      if (var1.player == null) {
         RobotAssembly.delivered = null;
         RobotBody.clearClient();
      } else {
         if (var1.screen == null) {
            while (KEY.consumeClick()) {
               PacketDistributor.sendToServer(new RobotAssembly.Edit(-1, -1), new CustomPacketPayload[0]);
            }
         }

         RobotAssembly.View var2 = RobotAssembly.delivered;
         if (var2 != null) {
            RobotAssembly.delivered = null;
            if (var1.screen instanceof RobotAssemblyClient.Editor var3) {
               var3.view = var2;
            } else if (var2.open() && var1.screen == null) {
               var1.setScreen(new RobotAssemblyClient.Editor(var2));
            }
         }
      }
   }

   static final class Editor extends Screen {
      private static final int HEAD = -923438;
      private static final int INSET = -283959002;
      private static final int EDGE = -10715016;
      private static final int AMBER = -936596;
      RobotAssembly.View view;
      final Vector3f[] projected = new Vector3f[RobotAssembly.CELLS.length];
      int ix = -1;
      int selected = -1;
      int carried = -1;
      boolean carriedMoved;
      boolean slim;
      CameraType previousCamera;
      float pointerX;
      float pointerY;
      PlayerModel<AbstractClientPlayer> mannequin;
      final Vector3f[][] corners = new Vector3f[RobotAssembly.CELLS.length][8];
      final float[][] volumes = new float[RobotAssembly.CELLS.length][6];
      final Matrix4f screenToAssembly = new Matrix4f();
      boolean frameReady;
      Direction pointedFace;
      private final Vector3f rayStart = new Vector3f();
      private final Vector3f rayEnd = new Vector3f();
      static final int[][] WIRES = new int[][]{{0, 1}, {1, 3}, {3, 2}, {2, 0}, {4, 5}, {5, 7}, {7, 6}, {6, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
      float yaw = 0.0F;
      float pitch = 6.0F;
      float zoom = 1.0F;
      boolean dragging = false;

      Editor(RobotAssembly.View var1) {
         super(Component.literal("机器躯体装配"));
         this.view = var1;
      }

      protected void init() {
         if (this.previousCamera == null) {
            this.previousCamera = this.minecraft.options.getCameraType();
            this.minecraft.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
         }

         this.slim = this.minecraft.player.getSkin().model() == Model.SLIM;
         this.mannequin = new PlayerModel(this.minecraft.getEntityModels().bakeLayer(this.slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), this.slim);
      }

      public void removed() {
         if (this.previousCamera != null) {
            this.minecraft.options.setCameraType(this.previousCamera);
         }
      }

      public boolean isPauseScreen() {
         return false;
      }

      void drawBody(GuiGraphics var1) {
         PoseStack var2 = var1.pose();
         var2.pushPose();
         var2.translate(0.5, 6.0, 0.0);
         VertexConsumer var3 = var1.bufferSource().getBuffer(RenderType.entityTranslucent(this.minecraft.player.getSkin().texture()));

         for (ModelPart var7 : new ModelPart[]{
            this.mannequin.head,
            this.mannequin.hat,
            this.mannequin.body,
            this.mannequin.jacket,
            this.mannequin.leftArm,
            this.mannequin.rightArm,
            this.mannequin.leftSleeve,
            this.mannequin.rightSleeve,
            this.mannequin.leftLeg,
            this.mannequin.rightLeg,
            this.mannequin.leftPants,
            this.mannequin.rightPants
         }) {
            var2.pushPose();
            var2.scale(4.0F, -4.0F, -4.0F);
            var7.render(var2, var3, 15728880, OverlayTexture.NO_OVERLAY, -1862270977);
            var2.popPose();
         }

         var1.flush();
         var2.popPose();
      }

      static void line(GuiGraphics var0, Vector3f var1, Vector3f var2, int var3) {
         float var4 = (float)Math.hypot((double)(var2.x - var1.x), (double)(var2.y - var1.y));
         PoseStack var5 = var0.pose();
         var5.pushPose();
         var5.translate(var1.x, var1.y, 0.0F);
         var5.mulPose(Axis.ZP.rotation((float)Math.atan2((double)(var2.y - var1.y), (double)(var2.x - var1.x))));
         var0.fill(0, 0, Math.max(1, Math.round(var4)), 1, var3);
         var5.popPose();
      }

      int inventoryX() {
         return this.width / 2 - 81;
      }

      int inventoryY() {
         return this.height - 69;
      }

      public void render(GuiGraphics var1, int var2, int var3, float var4) {
         var1.fill(0, 0, this.width, this.height, -1726997984);
         var1.fill(10, 30, this.width - 10, this.height - 73, 1427514409);
         var1.hLine(10, this.width - 10, 29, -10715016);
         var1.hLine(10, this.width - 10, this.height - 73, -10715016);
         var1.drawString(this.font, this.title, 15, 12, -923438, false);
         var1.drawString(this.font, Component.literal("拖动转身 · F 正面 · B 背面 · Esc 关闭"), this.width - 190, 12, -3287081, false);
         float var5 = Math.min((float)(this.height - 108) / 11.5F, (float)(this.width - 38) / 10.0F) * this.zoom;
         PoseStack var6 = var1.pose();
         var6.pushPose();
         var6.translate((double)this.width * 0.5, (double)(this.height - 88), 143.0);
         var6.scale(var5, -var5, var5);
         var6.mulPose(Axis.XP.rotationDegrees(this.pitch));
         var6.mulPose(Axis.YP.rotationDegrees(this.yaw));
         this.screenToAssembly.set(var6.last().pose()).invert();
         this.frameReady = true;
         Lighting.setupFor3DItems();
         if (!RobotBody.active(this.minecraft.player)) {
            this.drawBody(var1);
         }

         for (int var7 = 0; var7 < this.projected.length; var7++) {
            RobotAssembly.Cell var8 = RobotAssembly.CELLS[var7];
            RobotBodyRender.Bounds var9 = RobotBodyRender.bounds(var8, this.slim);
            float var10 = var9.width() * 4.0F;
            float var11 = var9.height() * 4.0F;
            float var12 = var9.depth() * 4.0F;
            float var13 = 0.5F + var9.x() * 4.0F;
            float var14 = 6.0F - (var9.y() + var9.height()) * 4.0F;
            float var15 = -(var9.z() + var9.depth()) * 4.0F;
            float[] var16 = this.volumes[var7];
            var16[0] = var13;
            var16[1] = var14;
            var16[2] = var15;
            var16[3] = var13 + var10;
            var16[4] = var14 + var11;
            var16[5] = var15 + var12;
            if (this.projected[var7] == null) {
               this.projected[var7] = new Vector3f();
            }

            var6.last().pose().transformPosition(this.projected[var7].set(var13 + var10 / 2.0F, var14 + var11 / 2.0F, var15 + var12 / 2.0F));

            for (int var17 = 0; var17 < 8; var17++) {
               if (this.corners[var7][var17] == null) {
                  this.corners[var7][var17] = new Vector3f();
               }

               var6.last()
                  .pose()
                  .transformPosition(
                     this.corners[var7][var17]
                        .set(
                           var13 + ((var17 & 1) == 0 ? 0.01F : var10 - 0.01F),
                           var14 + ((var17 & 2) == 0 ? 0.01F : var11 - 0.01F),
                           var15 + ((var17 & 4) == 0 ? 0.01F : var12 - 0.01F)
                        )
                  );
            }

            BlockState var37 = Block.stateById(this.view.blocks()[var7]);
            if (!var37.isAir()) {
               var6.pushPose();
               var6.translate(var13, var14, var15);
               var6.scale(var10, var11, var12);
               RobotBodyRender.renderCell(var37, var6, var1.bufferSource(), 15728880, OverlayTexture.NO_OVERLAY);
               var6.popPose();
            }
         }

         var1.flush();
         var6.popPose();
         Lighting.setupFor3DItems();
         int var18 = this.pick((double)var2, (double)var3);
         var6.pushPose();
         var6.translate(0.0F, 0.0F, 344.0F);

         for (int var19 = 0; var19 < this.corners.length; var19++) {
            int var23 = var19 != var18 && var19 != this.selected ? 1962145783 : -936596;

            for (int[] var36 : WIRES) {
               line(var1, this.corners[var19][var36[0]], this.corners[var19][var36[1]], var23);
            }
         }

         var6.popPose();
         if (var18 >= 0 || this.selected >= 0) {
            int var20 = var18 >= 0 ? var18 : this.selected;
            RobotAssembly.Cell var24 = RobotAssembly.CELLS[var20];
            Vector3f var29 = this.projected[var20];
            var6.pushPose();
            var6.translate(0.0F, 0.0F, 350.0F);
            int var32 = Math.round(var29.x);
            int var35 = Math.round(var29.y);
            var1.renderOutline(var32 - 4, var35 - 4, 9, 9, -936596);
            var1.drawString(this.font, Component.literal(var24.part() + "  " + var24.x() + "," + var24.y() + "," + var24.z()), 17, 37, -936596, false);
            var6.popPose();
         }

         var6.pushPose();
         var6.translate(0.0F, 0.0F, 360.0F);
         var1.drawString(
            this.font,
            Component.literal(this.ix < 0 ? "把背包里的方块拖到身体白框" : "拖放方块 · R 转向 · Shift+右键拆"),
            this.ix < 0 ? this.inventoryX() - 44 : this.inventoryX() - 32,
            this.inventoryY() - 10,
            -923438,
            false
         );

         for (int var21 = 0; var21 < 36; var21++) {
            int var25 = this.inventoryX() + 18 * (var21 % 9);
            int var30 = this.inventoryY() + 16 * (var21 / 9);
            var1.fill(var25, var30, var25 + 17, var30 + 15, var21 == this.ix ? -9285067 : -14865616);
            ItemStack var33 = this.minecraft.player.getInventory().getItem(var21);
            var1.renderItem(var33, var25, var30);
            var1.renderItemDecorations(this.font, var33, var25, var30);
         }

         var6.popPose();
         int var22 = this.inventory((double)var2, (double)var3);
         if (this.carried >= 0 && this.carriedMoved) {
            ItemStack var27 = this.minecraft.player.getInventory().getItem(this.carried);
            var6.pushPose();
            var6.translate(0.0F, 0.0F, 400.0F);
            var1.renderItem(var27, var2 - 8, var3 - 8);
            var6.popPose();
         } else if (var22 >= 0) {
            ItemStack var26 = this.minecraft.player.getInventory().getItem(var22);
            if (!var26.isEmpty()) {
               var1.renderTooltip(this.font, var26, var2, var3);
            }
         }
      }

      int inventory(double var1, double var3) {
         int var5 = (int)(var1 - (double)this.inventoryX());
         int var6 = (int)(var3 - (double)this.inventoryY());
         return var1 >= (double)this.inventoryX() && var3 >= (double)this.inventoryY() && var5 < 162 && var6 < 64 ? var6 / 16 * 9 + var5 / 18 : -1;
      }

      int pick(double var1, double var3) {
         if (this.frameReady && !(var3 < 32.0) && !(var3 > (double)(this.height - 74))) {
            Vector3f var5 = this.screenToAssembly.transformPosition(this.rayStart.set((float)var1, (float)var3, 4096.0F));
            Vector3f var6 = this.screenToAssembly.transformPosition(this.rayEnd.set((float)var1, (float)var3, -4096.0F)).sub(var5);
            int var7 = -1;
            float var8 = 1.0F;
            this.pointedFace = null;

            for (int var9 = 0; var9 < this.volumes.length; var9++) {
               float[] var10 = this.volumes[var9];
               float var11 = 0.0F;
               float var12 = var8;
               int var13 = -1;
               boolean var14 = false;

               for (int var15 = 0; var15 < 3 && var11 <= var12; var15++) {
                  float var16 = var5.get(var15);
                  float var17 = var6.get(var15);
                  if (Math.abs(var17) < 1.0E-6F) {
                     if (var16 < var10[var15] || var16 > var10[var15 + 3]) {
                        var11 = 1.0F;
                        var12 = 0.0F;
                     }
                  } else {
                     float var18 = (var10[var15] - var16) / var17;
                     float var19 = (var10[var15 + 3] - var16) / var17;
                     float var20 = Math.min(var18, var19);
                     if (var20 > var11) {
                        var11 = var20;
                        var13 = var15;
                        var14 = var17 < 0.0F;
                     }

                     var12 = Math.min(var12, Math.max(var18, var19));
                  }
               }

               if (var11 <= var12 && var11 < var8) {
                  var8 = var11;
                  var7 = var9;
                  if (var13 >= 0) {
                     this.pointedFace = Direction.get(
                        var14 ? AxisDirection.POSITIVE : AxisDirection.NEGATIVE, net.minecraft.core.Direction.Axis.values()[var13]
                     );
                  }
               }
            }

            return var7;
         } else {
            return -1;
         }
      }

      public boolean mouseClicked(double var1, double var3, int var5) {
         int var6 = this.inventory(var1, var3);
         if (var6 >= 0 && var5 == 0) {
            ItemStack var9 = this.minecraft.player.getInventory().getItem(var6);
            if (!var9.isEmpty() && RobotAssembly.pickableItem(var9)) {
               this.ix = var6;
               this.carried = var6;
               this.carriedMoved = false;
            }

            return true;
         } else if (var5 == 2) {
            this.dragging = true;
            return true;
         } else {
            int var7 = this.pick(var1, var3);
            if (var7 < 0 && var5 == 0) {
               this.dragging = true;
               return true;
            } else if (var7 < 0) {
               return false;
            } else {
               this.selected = var7;
               boolean var8 = this.ix >= 0 && RobotAssembly.wrench(this.minecraft.player.getInventory().getItem(this.ix));
               if (var8 && var5 == 0) {
                  PacketDistributor.sendToServer(new RobotAssembly.Edit(var7, -2 - this.ix), new CustomPacketPayload[0]);
               } else if (var5 == 0 && this.ix >= 0) {
                  PacketDistributor.sendToServer(new RobotAssembly.Edit(RobotAssembly.facingCell(var7, this.pointedFace), this.ix), new CustomPacketPayload[0]);
               } else if (var5 == 1 && hasShiftDown()) {
                  PacketDistributor.sendToServer(new RobotAssembly.Edit(var7, -1), new CustomPacketPayload[0]);
               } else if (var5 == 1) {
               }

               return true;
            }
         }
      }

      public boolean mouseReleased(double var1, double var3, int var5) {
         if (var5 == 0 && this.carried >= 0) {
            int var6 = this.pick(var1, var3);
            if (var6 >= 0 && this.carriedMoved && !RobotAssembly.wrench(this.minecraft.player.getInventory().getItem(this.carried))) {
               this.selected = var6;
               PacketDistributor.sendToServer(
                  new RobotAssembly.Edit(RobotAssembly.facingCell(var6, this.pointedFace), this.carried), new CustomPacketPayload[0]
               );
            }

            this.carried = -1;
            this.carriedMoved = false;
         }

         this.dragging = false;
         return true;
      }

      public boolean mouseDragged(double var1, double var3, int var5, double var6, double var8) {
         if (var5 == 0 && this.carried >= 0) {
            this.carriedMoved = true;
            return true;
         } else if (!this.dragging && var5 != 2) {
            return false;
         } else {
            this.yaw += (float)var6 * 0.7F;
            this.pitch = Math.max(-89.0F, Math.min(89.0F, this.pitch + (float)var8 * 0.55F));
            return true;
         }
      }

      public boolean mouseScrolled(double var1, double var3, double var5, double var7) {
         this.zoom = Math.max(0.55F, Math.min(1.35F, this.zoom + (float)var7 * 0.1F));
         return true;
      }

      public boolean keyPressed(int var1, int var2, int var3) {
         if (RobotAssemblyClient.KEY.matches(var1, var2)) {
            this.onClose();
            return true;
         } else if (var1 == 70) {
            this.yaw = 0.0F;
            this.pitch = 6.0F;
            return true;
         } else if (var1 == 66) {
            this.yaw = 180.0F;
            this.pitch = 6.0F;
            return true;
         } else if (var1 >= 49 && var1 <= 57) {
            int var4 = var1 - 49;
            if (RobotAssembly.pickableItem(this.minecraft.player.getInventory().getItem(var4))) {
               this.ix = var4;
            }

            return true;
         } else if (var1 == 258) {
            this.selected = Math.floorMod(this.selected + (hasShiftDown() ? -1 : 1), this.projected.length);
            return true;
         } else if (var1 == 257 && this.selected >= 0 && this.ix >= 0) {
            PacketDistributor.sendToServer(new RobotAssembly.Edit(this.selected, this.ix), new CustomPacketPayload[0]);
            return true;
         } else if (var1 == 82 && this.selected >= 0) {
            PacketDistributor.sendToServer(new RobotAssembly.Edit(this.selected, -65), new CustomPacketPayload[0]);
            return true;
         } else {
            if (var1 == 85 && this.selected >= 0) {
            }

            if (var1 == 261 && this.selected >= 0) {
               PacketDistributor.sendToServer(new RobotAssembly.Edit(this.selected, -1), new CustomPacketPayload[0]);
               return true;
            } else {
               return super.keyPressed(var1, var2, var3);
            }
         }
      }
   }
}
