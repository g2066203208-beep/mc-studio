package dev.realwalkers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Compact exposed Create linkage; the robot cell itself is the mounting housing. */
final class RobotMechanicalArmRender {
    private static final String[] PARTS={"lower_body","upper_body","claw_base","upper_claw_grip","lower_claw_grip"};
    private static final float SCALE=.55f;
    private static final boolean TRACE=Boolean.getBoolean("realwalkers.robot.traceMechanicalArm");
    private static List<List<BakedQuad>> parts=List.of();
    private static Object atlas;
    private static final java.util.Set<Direction> seen=java.util.EnumSet.noneOf(Direction.class);
    private RobotMechanicalArmRender(){}
    private static void load(){
        var manager=Minecraft.getInstance().getModelManager();
        var stamp=manager.getMissingModel();
        if(stamp==atlas)return;
        atlas=stamp;seen.clear();
        var result=new ArrayList<List<BakedQuad>>();
        for(String part:PARTS){
            var resource=ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath("create","block/mechanical_arm/"+part));
            var model=manager.getModel(resource);
            var quads=new ArrayList<BakedQuad>();
            if(model!=stamp){
                var rng=RandomSource.create(42);
                quads.addAll(model.getQuads(null,null,rng,ModelData.EMPTY,null));
                for(Direction side:Direction.values()){
                    rng.setSeed(42);quads.addAll(model.getQuads(null,side,rng,ModelData.EMPTY,null));
                }
            }
            result.add(List.copyOf(quads));
        }
        parts=List.copyOf(result);
    }
    static org.joml.Quaternionf mountRotation(Direction face){
        return switch(face){
            case UP -> Axis.XP.rotationDegrees(0);
            case DOWN -> Axis.XP.rotationDegrees(180);
            case NORTH -> Axis.XP.rotationDegrees(-90);
            case SOUTH -> Axis.XP.rotationDegrees(90);
            case WEST -> Axis.ZP.rotationDegrees(90);
            case EAST -> Axis.ZP.rotationDegrees(-90);
        };
    }
    static void draw(BlockState state,Direction face,PoseStack pose,MultiBufferSource sink,int light,int overlay){
        load();
        if(TRACE&&seen.add(face))com.mojang.logging.LogUtils.getLogger().info(
            "ROBOT_ARM_NATIVE face={} scale={} linkageOnly=true bakedParts={}",face,SCALE,parts.stream().map(List::size).toList());
        pose.pushPose();
        pose.mulPose(mountRotation(face));
        // Directly anchor the first joint to the body cell face. The whole
        // bottom chassis, rotating base and drive cog are intentionally omitted.
        pose.scale(SCALE,SCALE,SCALE);
        var buffer=sink.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        pose.translate(0,.055,0);
        pose.mulPose(Axis.XP.rotationDegrees(66));
        part(0,pose,buffer,light,overlay);
        pose.translate(0,0,-.875);pose.mulPose(Axis.XP.rotationDegrees(-36));
        part(1,pose,buffer,light,overlay);
        pose.translate(0,0,-.9375);pose.mulPose(Axis.XP.rotationDegrees(-20));
        part(2,pose,buffer,light,overlay);
        for(int grip=3;grip<=4;grip++){
            pose.pushPose();
            pose.translate(0,grip==3?.078125:-.078125,-.375);
            part(grip,pose,buffer,light,overlay);
            pose.popPose();
        }
        pose.popPose();
    }
    private static void part(int index,PoseStack pose,VertexConsumer buffer,int light,int overlay){
        for(var quad:parts.get(index))buffer.putBulkData(pose.last(),quad,1,1,1,1,light,overlay);
    }
}
