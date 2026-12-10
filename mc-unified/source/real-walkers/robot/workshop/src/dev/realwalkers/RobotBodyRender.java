package dev.realwalkers;

import java.util.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Reuse final poses; cache each bone's baked quad batch when equipment changes. */
public final class RobotBodyRender {
    private static final float PX=1f/16f;
    private static final List<Map<RobotBody.Shape,Mesh>> cache=List.of(new WeakHashMap<>(),new WeakHashMap<>());
    private static Object atlasStamp,bedAtlas,wheelAtlas,drillAtlas;
    private static final Map<BlockState,List<BakedQuad>> wheels=new IdentityHashMap<>();
    private static boolean wheel(BlockState s){
        return s.getBlock() instanceof com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlock || s.getBlock() instanceof com.simibubi.create.content.kinetics.waterwheel.LargeWaterWheelBlock;
    }
    private static List<BakedQuad> bakeWheel(BlockState s){
        boolean large=s.getBlock() instanceof com.simibubi.create.content.kinetics.waterwheel.LargeWaterWheelBlock;
        var key=new com.simibubi.create.content.kinetics.waterwheel.WaterWheelRenderer.ModelKey(
            large,s,net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState());
        var m=com.simibubi.create.content.kinetics.waterwheel.WaterWheelRenderer.generateModel(key);
        var rng=RandomSource.create(42);
        var quads=new ArrayList<BakedQuad>(m.getQuads(s,null,rng,ModelData.EMPTY,null));
        for(var side:Direction.values()){rng.setSeed(42);quads.addAll(m.getQuads(s,side,rng,ModelData.EMPTY,null));}
        return List.copyOf(quads);
    }
    private static final ModelResourceLocation DRILL_HEAD=ModelResourceLocation.standalone(
        ResourceLocation.fromNamespaceAndPath("create","block/mechanical_drill/head"));
    private static List<BakedQuad> drillHead=List.of();
    private static final boolean TRACE_DRILL=Boolean.getBoolean("realwalkers.robot.traceDrill");
    private static final EnumSet<Direction> tracedDrill=EnumSet.noneOf(Direction.class);
    private static boolean drill(BlockState state){
        return state.getBlock() instanceof com.simibubi.create.content.kinetics.drill.DrillBlock;
    }
    private static void renderDrillHead(BlockState state,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        var models=Minecraft.getInstance().getModelManager();
        var stamp=models.getMissingModel();
        if(drillAtlas!=stamp){
            drillAtlas=stamp;
            var model=models.getModel(DRILL_HEAD);
            if(model==stamp)drillHead=List.of();
            else{
                var rng=RandomSource.create(42);
                var heads=new ArrayList<BakedQuad>(model.getQuads(null,null,rng,ModelData.EMPTY,null));
                for(var side:Direction.values()){
                    rng.setSeed(42);
                    heads.addAll(model.getQuads(null,side,rng,ModelData.EMPTY,null));
                }
                drillHead=List.copyOf(heads);
            }
            tracedDrill.clear();
        }
        var face=state.getValue(com.simibubi.create.content.kinetics.drill.DrillBlock.FACING);
        if(TRACE_DRILL&&tracedDrill.add(face))com.mojang.logging.LogUtils.getLogger()
            .info("Robot Create drill head: facing={} sourceQuads={}",face,drillHead.size());
        if(drillHead.isEmpty())return;
        pose.pushPose();
        pose.translate(.5,.5,.5);
        // Create's partial points along +Z (south). Rotate about the block center.
        switch(face){
            case DOWN -> pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90));
            case UP -> pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-90));
            case NORTH -> pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180));
            case WEST -> pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-90));
            case EAST -> pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(90));
            default -> {}
        }
        pose.translate(-.5,-.5,-.5);
        var out=buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        for(var q:drillHead)out.putBulkData(pose.last(),q,1,1,1,1,light,overlay);
        pose.popPose();
    }
    private static ModelPart bedHead,bedFoot;
    static void renderCell(BlockState state,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        var mc=Minecraft.getInstance();
        if(drill(state)){
            mc.getBlockRenderer().renderSingleBlock(state,pose,buffers,light,overlay);
            renderDrillHead(state,pose,buffers,light,overlay);
        }else if(wheel(state)){
            mc.getBlockRenderer().renderSingleBlock(state,pose,buffers,light,overlay);
            var stamp=mc.getModelManager().getMissingModel();
            if(wheelAtlas!=stamp){wheels.clear();wheelAtlas=stamp;}
            var face=state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING);
            pose.pushPose();pose.translate(.5,.5,.5);
            if(face.getAxis().isHorizontal()){
                pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-face.toYRot()+180));
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90));
            }else if(face==Direction.DOWN)pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(180));
            pose.translate(-.5,-.5,-.5);
            var out=buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
            for(var q:wheels.computeIfAbsent(state,RobotBodyRender::bakeWheel))
                out.putBulkData(pose.last(),q,1,1,1,1,light,overlay);
            pose.popPose();
        }else if(state.getBlock() instanceof net.minecraft.world.level.block.BedBlock bed){
            var stamp=mc.getModelManager().getMissingModel();
            if(bedAtlas!=stamp){
                bedHead=mc.getEntityModels().bakeLayer(net.minecraft.client.model.geom.ModelLayers.BED_HEAD);
                bedFoot=mc.getEntityModels().bakeLayer(net.minecraft.client.model.geom.ModelLayers.BED_FOOT);
                bedAtlas=stamp;
            }
            var face=state.getValue(net.minecraft.world.level.block.BedBlock.FACING);
            var part=state.getValue(net.minecraft.world.level.block.BedBlock.PART);
            var model=part==net.minecraft.world.level.block.state.properties.BedPart.HEAD?bedHead:bedFoot;
            var mat=net.minecraft.client.renderer.Sheets.BED_TEXTURES[bed.getColor().getId()];
            pose.pushPose();
            pose.translate(0,.5625,0);
            pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90));
            pose.translate(.5,.5,.5);
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(180+face.toYRot()));
            pose.translate(-.5,-.5,-.5);
            model.render(pose,mat.buffer(buffers,RenderType::entitySolid),light,overlay);
            pose.popPose();
        }else mc.getBlockRenderer().renderSingleBlock(state,pose,buffers,light,overlay);
    }
    record Bounds(float x,float y,float z,float width,float height,float depth){}
    private record Special(BlockState state, Bounds bounds){}
    private record Mesh(List<List<BakedQuad>> bones,List<List<Special>> specials,
                        float groundedOffset, float xOffset, float zOffset){
        boolean occupied(int i){return !bones.get(i).isEmpty()||!specials.get(i).isEmpty();}
    }
    private RobotBodyRender(){}
    private static final boolean TRACE_POSE=Boolean.getBoolean("realwalkers.robot.tracePose");
    private static int lastTraceTick=-1;
    private static Mesh mesh(LivingEntity entity,RobotBody.Shape body){
        var mc=Minecraft.getInstance();
        var marker=mc.getModelManager().getMissingModel();
        if(marker!=atlasStamp){cache.forEach(Map::clear);atlasStamp=marker;}
        boolean slim=entity instanceof AbstractClientPlayer player && player.getSkin().model()==PlayerSkin.Model.SLIM;
        var selected=cache.get(slim?1:0);
        var mesh=selected.get(body);
        if(mesh==null){mesh=bake(body,slim);selected.put(body,mesh);}
        return mesh;
    }
    public static boolean draw(LivingEntity entity,HumanoidModel<?> source,PoseStack p,MultiBufferSource buffers,int light,int overlay) {
        var body=RobotBody.shape(entity);
        if(body==null)return false;
        if(body.boxes().isEmpty())return true;
        var mesh=mesh(entity,body);
        if(TRACE_POSE&&entity==Minecraft.getInstance().player&&entity.tickCount%4==0&&entity.tickCount!=lastTraceTick){
            lastTraceTick=entity.tickCount;
            com.mojang.logging.LogUtils.getLogger().info("Robot posed parts: tick={} arm={} {} leg={} {} occupiedArms={} {} occupiedLegs={} {}",
                entity.tickCount,source.rightArm.xRot,source.leftArm.xRot,source.rightLeg.xRot,source.leftLeg.xRot,
                mesh.occupied(2),mesh.occupied(3),mesh.occupied(4),mesh.occupied(5));
        }
        p.pushPose();
        p.translate(mesh.xOffset(),mesh.groundedOffset(),mesh.zOffset());
        drawBone(mesh,0,source.head,p,buffers,light,overlay);
        drawBone(mesh,1,source.body,p,buffers,light,overlay);
        drawBone(mesh,2,source.rightArm,p,buffers,light,overlay);
        drawBone(mesh,3,source.leftArm,p,buffers,light,overlay);
        drawBone(mesh,4,source.rightLeg,p,buffers,light,overlay);
        drawBone(mesh,5,source.leftLeg,p,buffers,light,overlay);
        p.popPose();
        return true;
    }
    public static boolean drawFirstPersonArm(AbstractClientPlayer player,boolean right,ModelPart arm,
            PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        var body=RobotBody.shape(player);
        if(body==null)return false;
        if(!body.boxes().isEmpty())drawBone(mesh(player,body),right?2:3,arm,pose,buffers,light,overlay);
        return true;
    }
    private static void drawBone(Mesh mesh,int i,ModelPart part,PoseStack p,MultiBufferSource buffers,int light,int overlay){
        var quads=mesh.bones.get(i);var specials=mesh.specials.get(i);
        if(quads.isEmpty()&&specials.isEmpty())return;
        var rest=part.getInitialPose();
        p.pushPose();
        // Keep final animated part transforms; the outer root positions the
        // actual assembly and leaves the source animation untouched.
        part.translateAndRotate(p);
        p.translate(-rest.x/16f,-rest.y/16f,-rest.z/16f);
        var pose=p.last();
        if(!quads.isEmpty()){
            var v=buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
            for(BakedQuad q:quads)v.putBulkData(pose,q,1,1,1,1,light,overlay);
        }
        for(Special special:specials){
            var box=special.bounds();
            p.pushPose();
            p.translate(box.x(),box.y()+box.height(),box.z()+box.depth());
            p.scale(box.width(),-box.height(),-box.depth());
            renderCell(special.state(),p,buffers,light,overlay);
            p.popPose();
        }
        p.popPose();
    }
    private static int group(RobotAssembly.Cell c){return switch(c.part()){
        case "头部"->0;case "躯干"->1;case "左臂"->2;case "右臂"->3;case "左腿"->4;default->5;
    };}
    private static String pos(int x,int y,int z){return x+":"+y+":"+z;}
    static Bounds bounds(RobotAssembly.Cell c,boolean slim){
        // Reuse persisted cell IDs; partition the authentic vanilla visual bounds.
        // Head: 8x8x8. Body: 8x12x4. Arms: 4x12x4 or 3x12x4. Legs: 4x12x4.
        float width=4,height=3,x=(c.x()-1)*4,y=24-(c.y()+1)*3,z=-2;
        switch(group(c)){
            case 0 -> { y=(9-c.y())*4-8; height=4; z=-4*c.z(); }
            case 2 -> { if(slim){ x=-7;width=3; } }
            case 3 -> { if(slim)width=3; }
            case 4 -> x+=.1f;
            case 5 -> x-=.1f;
        }
        return new Bounds(x*PX,y*PX,z*PX,width*PX,height*PX,4*PX);
    }
    private static Mesh bake(RobotBody.Shape b,boolean slim){
        Map<String,BlockState> occupied=new HashMap<>();
        List<List<BakedQuad>> groups=new ArrayList<>();
        List<List<Special>> specials=new ArrayList<>();
        for(int i=0;i<6;i++){groups.add(new ArrayList<>());specials.add(new ArrayList<>());}
        var cells=RobotAssembly.CELLS;
        for(int i=0;i<cells.length;i++){
            var c=cells[i];var s=Block.stateById(b.states()[i]);
            if(!s.isAir())occupied.put(pos(c.x(),c.y(),c.z()),s);
        }
        float bottom=-Float.MAX_VALUE, minX=Float.MAX_VALUE, minZ=Float.MAX_VALUE;
        float maxX=-Float.MAX_VALUE, maxZ=-Float.MAX_VALUE;
        boolean torso=false, head=false;
        var renderer=Minecraft.getInstance().getBlockRenderer();
        var rng=RandomSource.create(0);
        for(int i=0;i<cells.length;i++){
            var c=cells[i];var s=Block.stateById(b.states()[i]);
            if(s.isAir())continue;
            var box=bounds(c,slim);
            bottom=Math.max(bottom,box.y()+box.height());
            minX=Math.min(minX,box.x()); maxX=Math.max(maxX,box.x()+box.width());
            minZ=Math.min(minZ,box.z()); maxZ=Math.max(maxZ,box.z()+box.depth());
            torso|=group(c)==1;
            head|=group(c)==0;
            if(s.getRenderShape()==RenderShape.ENTITYBLOCK_ANIMATED||wheel(s)||drill(s)){
                specials.get(group(c)).add(new Special(s,box));continue;
            }
            var m=renderer.getBlockModel(s);var out=groups.get(group(c));
            for(Direction d:Direction.values()){
                // Never cull against a differently animated part. Opaque cube faces on
                // the same bone may be omitted; non-cubes and translucent blocks remain.
                int nearX=c.x()+d.getStepX(),nearY=c.y()+d.getStepY(),nearZ=c.z()+d.getStepZ();
                var adjacent=occupied.get(pos(nearX,nearY,nearZ));
                boolean covered=false;
                if(adjacent!=null&&s.getBlock()==adjacent.getBlock()
                    && s.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,net.minecraft.core.BlockPos.ZERO)){
                    for(var n:cells)if(n.x()==nearX&&n.y()==nearY&&n.z()==nearZ){covered=group(c)==group(n);break;}
                }
                if(!covered){rng.setSeed(42);transform(out,m.getQuads(s,d,rng,ModelData.EMPTY,null),box);}
            }
            rng.setSeed(42);transform(out,m.getQuads(s,null,rng,ModelData.EMPTY,null),box);
        }
        // Vanilla model-space +Y points down; 24 pixels is the full model's
        // foot plane. Occupied-only layouts move down without shrinking.
        if(occupied.isEmpty())return new Mesh(groups,specials,0,0,0);
        // Preserve the vanilla root whenever the assembly has a head/torso.
        // Otherwise rotate the remaining parts around their own center.
        return new Mesh(groups,specials,24*PX-bottom,
            torso||head?0:-(minX+maxX)*.5f, torso||head?0:-(minZ+maxZ)*.5f);
    }
    private static void transform(List<BakedQuad> to,List<BakedQuad> from,Bounds b){
        for(var q:from){
            int[] v=q.getVertices().clone();int size=v.length/4;
            for(int i=0;i<4;i++){
                int j=i*size;
                v[j]=Float.floatToRawIntBits(b.x()+Float.intBitsToFloat(v[j])*b.width());
                v[j+1]=Float.floatToRawIntBits(b.y()+(1-Float.intBitsToFloat(v[j+1]))*b.height());
                v[j+2]=Float.floatToRawIntBits(b.z()+(1-Float.intBitsToFloat(v[j+2]))*b.depth());
                if(size>7){
                    int n=v[j+7];v[j+7]=(n&0xff0000ff)|((-(byte)(n>>>8)&255)<<8)|((-(byte)(n>>>16)&255)<<16);
                }
            }
            var d=q.getDirection();
            to.add(new BakedQuad(v,q.getTintIndex(),d.getAxis()==Direction.Axis.X?d:d.getOpposite(),q.getSprite(),q.isShade()));
        }
    }
}
