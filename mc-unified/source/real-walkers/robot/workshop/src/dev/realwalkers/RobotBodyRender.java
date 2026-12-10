package dev.realwalkers;

import java.util.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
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
    private static final double UNIT=RobotBody.UNIT;
    private static final Map<RobotBody.Shape,Mesh> cache=new WeakHashMap<>();
    private static Object atlasStamp;
    private record Mesh(List<List<BakedQuad>> bones){}
    private RobotBodyRender(){}
    public static boolean draw(LivingEntity entity,HumanoidModel<?> source,PoseStack p,MultiBufferSource buffers,int light,int overlay) {
        var body=RobotBody.shape(entity);
        if(body==null)return false;
        if(body.boxes().isEmpty())return true;
        var mc=Minecraft.getInstance();
        var marker=mc.getModelManager().getMissingModel();
        if(marker!=atlasStamp){cache.clear();atlasStamp=marker;}
        var mesh=cache.computeIfAbsent(body,RobotBodyRender::bake);
        ModelPart[] joints={source.head,source.body,source.rightArm,source.leftArm,source.rightLeg,source.leftLeg};
        var v=buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        for(int i=0;i<joints.length;i++){
            var quads=mesh.bones.get(i);if(quads.isEmpty())continue;
            ModelPart part=joints[i];var rest=part.getInitialPose();
            p.pushPose();
            p.translate(0,body.bottom()*UNIT,0);
            part.translateAndRotate(p);
            p.translate(-rest.x/16f,-rest.y/16f,-rest.z/16f);
            var pose=p.last();
            for(BakedQuad q:quads)v.putBulkData(pose,q,1,1,1,1,light,overlay);
            p.popPose();
        }
        return true;
    }
    private static int group(RobotAssembly.Cell c){return switch(c.part()){
        case "头部"->0;case "躯干"->1;case "左臂"->2;case "右臂"->3;case "左腿"->4;default->5;
    };}
    private static String pos(int x,int y,int z){return x+":"+y+":"+z;}
    private static Mesh bake(RobotBody.Shape b){
        Map<String,BlockState> occupied=new HashMap<>();
        List<List<BakedQuad>> groups=new ArrayList<>();
        for(int i=0;i<6;i++)groups.add(new ArrayList<>());
        var cells=RobotAssembly.CELLS;
        for(int i=0;i<cells.length;i++){
            var c=cells[i];var s=Block.stateById(b.states()[i]);
            if(!s.isAir())occupied.put(pos(c.x(),c.y(),c.z()),s);
        }
        var renderer=Minecraft.getInstance().getBlockRenderer();
        var rng=RandomSource.create(0);
        for(int i=0;i<cells.length;i++){
            var c=cells[i];var s=Block.stateById(b.states()[i]);
            if(s.isAir())continue;
            var m=renderer.getBlockModel(s);var out=groups.get(group(c));
            var x=(c.x()-1)*UNIT;var y=1.501-(c.y()+1)*UNIT;var z=(c.z()-.5)*UNIT;
            for(Direction d:Direction.values()){
                // Never cull against a differently animated part. Opaque cube faces on
                // the same bone may be omitted; non-cubes and translucent blocks remain.
                int nearX=c.x()+d.getStepX(),nearY=c.y()-d.getStepY(),nearZ=c.z()+d.getStepZ();
                var adjacent=occupied.get(pos(nearX,nearY,nearZ));
                boolean covered=false;
                if(adjacent!=null&&s.getBlock()==adjacent.getBlock()
                    && s.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,net.minecraft.core.BlockPos.ZERO)){
                    for(var n:cells)if(n.x()==nearX&&n.y()==nearY&&n.z()==nearZ){covered=group(c)==group(n);break;}
                }
                if(!covered){rng.setSeed(42);transform(out,m.getQuads(s,d,rng,ModelData.EMPTY,null),x,y,z);}
            }
            rng.setSeed(42);transform(out,m.getQuads(s,null,rng,ModelData.EMPTY,null),x,y,z);
        }
        return new Mesh(groups);
    }
    private static void transform(List<BakedQuad> to,List<BakedQuad> from,double x,double y,double z){
        for(var q:from){
            int[] v=q.getVertices().clone();int size=v.length/4;
            for(int i=0;i<4;i++){
                int j=i*size;
                v[j]=Float.floatToRawIntBits((float)(x+Float.intBitsToFloat(v[j])*UNIT));
                v[j+1]=Float.floatToRawIntBits((float)(y+Float.intBitsToFloat(v[j+1])*UNIT));
                v[j+2]=Float.floatToRawIntBits((float)(z+Float.intBitsToFloat(v[j+2])*UNIT));
            }
            to.add(new BakedQuad(v,q.getTintIndex(),q.getDirection(),q.getSprite(),q.isShade()));
        }
    }
}
