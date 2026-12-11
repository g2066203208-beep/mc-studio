package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import com.simibubi.create.content.kinetics.drill.DrillBlock;
import com.simibubi.create.content.kinetics.waterwheel.LargeWaterWheelBlock;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlock;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelRenderer;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelRenderer.ModelKey;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.PlayerSkin.Model;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.client.model.data.ModelData;

public final class RobotBodyRender {
   private static final float PX = 0.0625F;
   private static final List<Map<RobotBody.Shape, RobotBodyRender.Mesh>> cache = List.of(new WeakHashMap<>(), new WeakHashMap<>());
   private static Object atlasStamp;
   private static Object bedAtlas;
   private static Object wheelAtlas;
   private static Object drillAtlas;
   private static final Map<BlockState, List<BakedQuad>> wheels = new IdentityHashMap<>();
   private static final ModelResourceLocation DRILL_HEAD = ModelResourceLocation.standalone(
      ResourceLocation.fromNamespaceAndPath("create", "block/mechanical_drill/head")
   );
   private static List<BakedQuad> drillHead = List.of();
   private static final boolean TRACE_DRILL = Boolean.getBoolean("realwalkers.robot.traceDrill");
   private static final EnumSet<Direction> tracedDrill = EnumSet.noneOf(Direction.class);
   private static ModelPart bedHead;
   private static ModelPart bedFoot;
   private static final boolean TRACE_POSE = Boolean.getBoolean("realwalkers.robot.tracePose");
   private static int lastTraceTick = -1;

   private static boolean wheel(BlockState var0) {
      return var0.getBlock() instanceof WaterWheelBlock || var0.getBlock() instanceof LargeWaterWheelBlock;
   }

   private static List<BakedQuad> bakeWheel(BlockState var0) {
      boolean var1 = var0.getBlock() instanceof LargeWaterWheelBlock;
      ModelKey var2 = new ModelKey(var1, var0, Blocks.OAK_PLANKS.defaultBlockState());
      BakedModel var3 = WaterWheelRenderer.generateModel(var2);
      RandomSource var4 = RandomSource.create(42L);
      ArrayList var5 = new ArrayList(var3.getQuads(var0, null, var4, ModelData.EMPTY, null));

      for (Direction var9 : Direction.values()) {
         var4.setSeed(42L);
         var5.addAll(var3.getQuads(var0, var9, var4, ModelData.EMPTY, null));
      }

      return List.copyOf(var5);
   }

   private static boolean drill(BlockState var0) {
      return var0.getBlock() instanceof DrillBlock;
   }

   private static void renderDrillHead(BlockState var0, PoseStack var1, MultiBufferSource var2, int var3, int var4) {
      ModelManager var5 = Minecraft.getInstance().getModelManager();
      BakedModel var6 = var5.getMissingModel();
      if (drillAtlas != var6) {
         drillAtlas = var6;
         BakedModel var7 = var5.getModel(DRILL_HEAD);
         if (var7 == var6) {
            drillHead = List.of();
         } else {
            RandomSource var8 = RandomSource.create(42L);
            ArrayList var9 = new ArrayList(var7.getQuads(null, null, var8, ModelData.EMPTY, null));

            for (Direction var13 : Direction.values()) {
               var8.setSeed(42L);
               var9.addAll(var7.getQuads(null, var13, var8, ModelData.EMPTY, null));
            }

            drillHead = List.copyOf(var9);
         }

         tracedDrill.clear();
      }

      Direction var14 = (Direction)var0.getValue(DrillBlock.FACING);
      if (TRACE_DRILL && tracedDrill.add(var14)) {
         LogUtils.getLogger().info("Robot Create drill head: facing={} sourceQuads={}", var14, drillHead.size());
      }

      if (!drillHead.isEmpty()) {
         var1.pushPose();
         var1.translate(0.5, 0.5, 0.5);
         switch (var14) {
            case DOWN:
               var1.mulPose(Axis.XP.rotationDegrees(90.0F));
               break;
            case UP:
               var1.mulPose(Axis.XP.rotationDegrees(-90.0F));
               break;
            case NORTH:
               var1.mulPose(Axis.YP.rotationDegrees(180.0F));
               break;
            case WEST:
               var1.mulPose(Axis.YP.rotationDegrees(-90.0F));
               break;
            case EAST:
               var1.mulPose(Axis.YP.rotationDegrees(90.0F));
         }

         var1.translate(-0.5, -0.5, -0.5);
         VertexConsumer var15 = var2.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));

         for (BakedQuad var17 : drillHead) {
            var15.putBulkData(var1.last(), var17, 1.0F, 1.0F, 1.0F, 1.0F, var3, var4);
         }

         var1.popPose();
      }
   }

   static void renderCell(BlockState var0, PoseStack var1, MultiBufferSource var2, int var3, int var4) {
      Minecraft var5 = Minecraft.getInstance();
      if (drill(var0)) {
         var5.getBlockRenderer().renderSingleBlock(var0, var1, var2, var3, var4);
         renderDrillHead(var0, var1, var2, var3, var4);
      } else if (wheel(var0)) {
         var5.getBlockRenderer().renderSingleBlock(var0, var1, var2, var3, var4);
         BakedModel var7 = var5.getModelManager().getMissingModel();
         if (wheelAtlas != var7) {
            wheels.clear();
            wheelAtlas = var7;
         }

         Direction var8 = (Direction)var0.getValue(BlockStateProperties.FACING);
         var1.pushPose();
         var1.translate(0.5, 0.5, 0.5);
         if (var8.getAxis().isHorizontal()) {
            var1.mulPose(Axis.YP.rotationDegrees(-var8.toYRot() + 180.0F));
            var1.mulPose(Axis.XP.rotationDegrees(90.0F));
         } else if (var8 == Direction.DOWN) {
            var1.mulPose(Axis.XP.rotationDegrees(180.0F));
         }

         var1.translate(-0.5, -0.5, -0.5);
         VertexConsumer var9 = var2.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));

         for (BakedQuad var11 : wheels.computeIfAbsent(var0, RobotBodyRender::bakeWheel)) {
            var9.putBulkData(var1.last(), var11, 1.0F, 1.0F, 1.0F, 1.0F, var3, var4);
         }

         var1.popPose();
      } else if (var0.getBlock() instanceof BedBlock var6) {
         BakedModel var13 = var5.getModelManager().getMissingModel();
         if (bedAtlas != var13) {
            bedHead = var5.getEntityModels().bakeLayer(ModelLayers.BED_HEAD);
            bedFoot = var5.getEntityModels().bakeLayer(ModelLayers.BED_FOOT);
            bedAtlas = var13;
         }

         Direction var14 = (Direction)var0.getValue(BedBlock.FACING);
         BedPart var15 = (BedPart)var0.getValue(BedBlock.PART);
         ModelPart var16 = var15 == BedPart.HEAD ? bedHead : bedFoot;
         Material var17 = Sheets.BED_TEXTURES[var6.getColor().getId()];
         var1.pushPose();
         var1.translate(0.0, 0.5625, 0.0);
         var1.mulPose(Axis.XP.rotationDegrees(90.0F));
         var1.translate(0.5, 0.5, 0.5);
         var1.mulPose(Axis.ZP.rotationDegrees(180.0F + var14.toYRot()));
         var1.translate(-0.5, -0.5, -0.5);
         var16.render(var1, var17.buffer(var2, RenderType::entitySolid), var3, var4);
         var1.popPose();
      } else {
         var5.getBlockRenderer().renderSingleBlock(var0, var1, var2, var3, var4);
      }
   }

   private RobotBodyRender() {
   }

   private static RobotBodyRender.Mesh mesh(LivingEntity var0, RobotBody.Shape var1) {
      Minecraft var2 = Minecraft.getInstance();
      BakedModel var3 = var2.getModelManager().getMissingModel();
      if (var3 != atlasStamp) {
         cache.forEach(Map::clear);
         atlasStamp = var3;
      }

      boolean var10000;
      label24: {
         if (var0 instanceof AbstractClientPlayer var5 && var5.getSkin().model() == Model.SLIM) {
            var10000 = true;
            break label24;
         }

         var10000 = false;
      }

      boolean var4 = var10000;
      Map var7 = cache.get(var4 ? 1 : 0);
      RobotBodyRender.Mesh var6 = (RobotBodyRender.Mesh)var7.get(var1);
      if (var6 == null) {
         var6 = bake(var1, var4);
         var7.put(var1, var6);
      }

      return var6;
   }

   public static boolean draw(LivingEntity var0, HumanoidModel<?> var1, PoseStack var2, MultiBufferSource var3, int var4, int var5) {
      RobotBody.Shape var6 = RobotBody.shape(var0);
      if (var6 == null) {
         return false;
      } else if (var6.boxes().isEmpty()) {
         return true;
      } else {
         RobotBodyRender.Mesh var7 = mesh(var0, var6);
         if (TRACE_POSE && var0 == Minecraft.getInstance().player && var0.tickCount % 4 == 0 && var0.tickCount != lastTraceTick) {
            lastTraceTick = var0.tickCount;
            LogUtils.getLogger()
               .info(
                  "Robot posed parts: tick={} arm={} {} leg={} {} occupiedArms={} {} occupiedLegs={} {}",
                  new Object[]{
                     var0.tickCount,
                     var1.rightArm.xRot,
                     var1.leftArm.xRot,
                     var1.rightLeg.xRot,
                     var1.leftLeg.xRot,
                     var7.occupied(2),
                     var7.occupied(3),
                     var7.occupied(4),
                     var7.occupied(5)
                  }
               );
         }

         var2.pushPose();
         var2.translate(var7.xOffset(), var7.groundedOffset(), var7.zOffset());
         drawBone(var7, 0, var1.head, var2, var3, var4, var5);
         drawBone(var7, 1, var1.body, var2, var3, var4, var5);
         drawBone(var7, 2, var1.rightArm, var2, var3, var4, var5);
         drawBone(var7, 3, var1.leftArm, var2, var3, var4, var5);
         drawBone(var7, 4, var1.rightLeg, var2, var3, var4, var5);
         drawBone(var7, 5, var1.leftLeg, var2, var3, var4, var5);
         var2.popPose();
         return true;
      }
   }

   public static boolean drawFirstPersonArm(AbstractClientPlayer var0, boolean var1, ModelPart var2, PoseStack var3, MultiBufferSource var4, int var5, int var6) {
      RobotBody.Shape var7 = RobotBody.shape(var0);
      if (var7 == null) {
         return false;
      } else {
         if (!var7.boxes().isEmpty()) {
            drawBone(mesh(var0, var7), var1 ? 2 : 3, var2, var3, var4, var5, var6);
         }

         return true;
      }
   }

   private static void drawBone(RobotBodyRender.Mesh var0, int var1, ModelPart var2, PoseStack var3, MultiBufferSource var4, int var5, int var6) {
      List<BakedQuad> var7 = var0.bones.get(var1);
      List<RobotBodyRender.Special> var8 = var0.specials.get(var1);
      if (!var7.isEmpty() || !var8.isEmpty()) {
         PartPose var9 = var2.getInitialPose();
         var3.pushPose();
         var2.translateAndRotate(var3);
         var3.translate(-var9.x / 16.0F, -var9.y / 16.0F, -var9.z / 16.0F);
         Pose var10 = var3.last();
         if (!var7.isEmpty()) {
            VertexConsumer var11 = var4.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));

            for (BakedQuad var13 : var7) {
               var11.putBulkData(var10, var13, 1.0F, 1.0F, 1.0F, 1.0F, var5, var6);
            }
         }

         for (RobotBodyRender.Special var15 : var8) {
            RobotBodyRender.Bounds var16 = var15.bounds();
            var3.pushPose();
            var3.translate(var16.x(), var16.y() + var16.height(), var16.z() + var16.depth());
            var3.scale(var16.width(), -var16.height(), -var16.depth());
            renderCell(var15.state(), var3, var4, var5, var6);
            var3.popPose();
         }

         var3.popPose();
      }
   }

   private static int group(RobotAssembly.Cell var0) {
      String var1 = var0.part();

      return switch (var1) {
         case "头部" -> 0;
         case "躯干" -> 1;
         case "左臂" -> 2;
         case "右臂" -> 3;
         case "左腿" -> 4;
         default -> 5;
      };
   }

   private static String pos(int var0, int var1, int var2) {
      return var0 + ":" + var1 + ":" + var2;
   }

   static RobotBodyRender.Bounds bounds(RobotAssembly.Cell var0, boolean var1) {
      float var2 = 4.0F;
      float var3 = 3.0F;
      float var4 = (float)((var0.x() - 1) * 4);
      float var5 = (float)(24 - (var0.y() + 1) * 3);
      float var6 = -2.0F;
      switch (group(var0)) {
         case 0:
            var5 = (float)((9 - var0.y()) * 4 - 8);
            var3 = 4.0F;
            var6 = (float)(-4 * var0.z());
         case 1:
         default:
            break;
         case 2:
            if (var1) {
               var4 = -7.0F;
               var2 = 3.0F;
            }
            break;
         case 3:
            if (var1) {
               var2 = 3.0F;
            }
            break;
         case 4:
            var4 += 0.1F;
            break;
         case 5:
            var4 -= 0.1F;
      }

      return new RobotBodyRender.Bounds(var4 * 0.0625F, var5 * 0.0625F, var6 * 0.0625F, var2 * 0.0625F, var3 * 0.0625F, 0.25F);
   }

   private static RobotBodyRender.Mesh bake(RobotBody.Shape var0, boolean var1) {
      HashMap var2 = new HashMap();
      ArrayList var3 = new ArrayList();
      ArrayList var4 = new ArrayList();

      for (int var5 = 0; var5 < 6; var5++) {
         var3.add(new ArrayList());
         var4.add(new ArrayList());
      }

      RobotAssembly.Cell[] var34 = RobotAssembly.CELLS;

      for (int var6 = 0; var6 < var34.length; var6++) {
         RobotAssembly.Cell var7 = var34[var6];
         BlockState var8 = Block.stateById(var0.states()[var6]);
         if (!var8.isAir()) {
            var2.put(pos(var7.x(), var7.y(), var7.z()), var8);
         }
      }

      float var35 = -Float.MAX_VALUE;
      float var36 = Float.MAX_VALUE;
      float var37 = Float.MAX_VALUE;
      float var9 = -Float.MAX_VALUE;
      float var10 = -Float.MAX_VALUE;
      boolean var11 = false;
      boolean var12 = false;
      BlockRenderDispatcher var13 = Minecraft.getInstance().getBlockRenderer();
      RandomSource var14 = RandomSource.create(0L);

      for (int var15 = 0; var15 < var34.length; var15++) {
         RobotAssembly.Cell var16 = var34[var15];
         BlockState var17 = Block.stateById(var0.states()[var15]);
         if (!var17.isAir()) {
            RobotBodyRender.Bounds var18 = bounds(var16, var1);
            var35 = Math.max(var35, var18.y() + var18.height());
            var36 = Math.min(var36, var18.x());
            var9 = Math.max(var9, var18.x() + var18.width());
            var37 = Math.min(var37, var18.z());
            var10 = Math.max(var10, var18.z() + var18.depth());
            var11 |= group(var16) == 1;
            var12 |= group(var16) == 0;
            if (var17.getRenderShape() != RenderShape.ENTITYBLOCK_ANIMATED && !wheel(var17) && !drill(var17)) {
               BakedModel var19 = var13.getBlockModel(var17);
               List var20 = (List)var3.get(group(var16));

               for (Direction var24 : Direction.values()) {
                  int var25 = var16.x() + var24.getStepX();
                  int var26 = var16.y() + var24.getStepY();
                  int var27 = var16.z() + var24.getStepZ();
                  BlockState var28 = (BlockState)var2.get(pos(var25, var26, var27));
                  boolean var29 = false;
                  if (var28 != null && var17.getBlock() == var28.getBlock() && var17.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) {
                     for (RobotAssembly.Cell var33 : var34) {
                        if (var33.x() == var25 && var33.y() == var26 && var33.z() == var27) {
                           var29 = group(var16) == group(var33);
                           break;
                        }
                     }
                  }

                  if (!var29) {
                     var14.setSeed(42L);
                     transform(var20, var19.getQuads(var17, var24, var14, ModelData.EMPTY, null), var18);
                  }
               }

               var14.setSeed(42L);
               transform(var20, var19.getQuads(var17, null, var14, ModelData.EMPTY, null), var18);
            } else {
               ((List)var4.get(group(var16))).add(new RobotBodyRender.Special(var17, var18));
            }
         }
      }

      return var2.isEmpty()
         ? new RobotBodyRender.Mesh(var3, var4, 0.0F, 0.0F, 0.0F)
         : new RobotBodyRender.Mesh(
            var3, var4, 1.5F - var35, !var11 && !var12 ? -(var36 + var9) * 0.5F : 0.0F, !var11 && !var12 ? -(var37 + var10) * 0.5F : 0.0F
         );
   }

   private static void transform(List<BakedQuad> var0, List<BakedQuad> var1, RobotBodyRender.Bounds var2) {
      for (BakedQuad var4 : var1) {
         int[] var5 = (int[])var4.getVertices().clone();
         int var6 = var5.length / 4;

         for (int var7 = 0; var7 < 4; var7++) {
            int var8 = var7 * var6;
            var5[var8] = Float.floatToRawIntBits(var2.x() + Float.intBitsToFloat(var5[var8]) * var2.width());
            var5[var8 + 1] = Float.floatToRawIntBits(var2.y() + (1.0F - Float.intBitsToFloat(var5[var8 + 1])) * var2.height());
            var5[var8 + 2] = Float.floatToRawIntBits(var2.z() + (1.0F - Float.intBitsToFloat(var5[var8 + 2])) * var2.depth());
            if (var6 > 7) {
               int var9 = var5[var8 + 7];
               var5[var8 + 7] = var9 & -16776961 | (-((byte)(var9 >>> 8)) & 0xFF) << 8 | (-((byte)(var9 >>> 16)) & 0xFF) << 16;
            }
         }

         Direction var10 = var4.getDirection();
         var0.add(
            new BakedQuad(
               var5,
               var4.getTintIndex(),
               var10.getAxis() == net.minecraft.core.Direction.Axis.X ? var10 : var10.getOpposite(),
               var4.getSprite(),
               var4.isShade()
            )
         );
      }
   }

   static record Bounds(float x, float y, float z, float width, float height, float depth) {
   }

   private static record Mesh(List<List<BakedQuad>> bones, List<List<RobotBodyRender.Special>> specials, float groundedOffset, float xOffset, float zOffset) {
      boolean occupied(int var1) {
         return !this.bones.get(var1).isEmpty() || !this.specials.get(var1).isEmpty();
      }
   }

   private static record Special(BlockState state, RobotBodyRender.Bounds bounds) {
   }
}
