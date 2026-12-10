package dev.realwalkers;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;
import org.joml.Matrix4f;

final class NightmareModel<T extends net.minecraft.world.entity.LivingEntity> extends PlayerModel<T> {
    private static final RenderType SHADE=RenderType.entityTranslucentCull(ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/undead/recovery_white.png"));
    private static final boolean MOB_COMBAT=net.neoforged.fml.ModList.get().isLoaded("better_mob_combat_reimagined");
    private static final class Mob {
        static boolean attacking(net.minecraft.world.entity.LivingEntity actor){
            return actor instanceof bmc_re.better_mob_combat.api.MobAnimationAccess a && a.bmc$isAttackAnimationActive();
        }
    }
    private final ModelPart[] bones,shells;
    private final NightmareMesh mesh;
    private final java.util.function.Function<String,ModelPart> touchBones=this::touchBone;
    private ModelPart touchBone(String key){
        return switch(key){
            case "head"->head; case "body"->body;
            case "right_arm"->rightArm; case "left_arm"->leftArm;
            case "right_leg"->rightLeg; case "left_leg"->leftLeg;
            default->null;
        };
    }
    java.util.function.Function<String,ModelPart> touchParts(){return touchBones;}
    private final float[][] rest;
    private int lod;
    private boolean combat;
    private float clock,phase;
    private final Matrix4f torso=new Matrix4f(),joint=new Matrix4f();
    private final Vector3f a=new Vector3f(),b=new Vector3f(),n=new Vector3f();
    NightmareModel(ModelPart root,boolean slim){
        super(root,slim);
        bones=new ModelPart[]{head,body,rightArm,leftArm,rightLeg,leftLeg};
        shells=new ModelPart[]{hat,jacket,rightSleeve,leftSleeve,rightPants,leftPants};
        mesh=slim?NightmareMesh.SLIM:NightmareMesh.WIDE;
        float armY=slim?2.5f:2;
        rest=new float[][]{{0,0,0},{0,0,0},{-5/16f,armY/16,0},{5/16f,armY/16,0},{-1.9f/16,12/16f,0},{1.9f/16,12/16f,0}};
    }
    @Override public void setupAnim(T actor,float phase,float speed,float age,float yaw,float pitch){
        super.setupAnim(actor,phase,speed,age,yaw,pitch);
        sample(actor,speed,age);
    }
    void sample(T actor,float speed,float age){
        var camera=Minecraft.getInstance().cameraEntity;
        double dist=camera==null?0:camera.distanceToSqr(actor);
        lod=dist>22*22?2:dist>11*11?1:0;
        combat=WingCombatSignal.strength(actor,Math.clamp(age-actor.tickCount,0,1))>.05f
          || (MOB_COMBAT && Mob.attacking(actor));
        clock=age;phase=(actor.getUUID().hashCode()&255)*.025f;
    }
    void readFinalPose(PlayerModel<?> vanilla){
        ModelPart[] source={vanilla.head,vanilla.body,vanilla.rightArm,vanilla.leftArm,vanilla.rightLeg,vanilla.leftLeg};
        ModelPart[] outer={vanilla.hat,vanilla.jacket,vanilla.rightSleeve,vanilla.leftSleeve,vanilla.rightPants,vanilla.leftPants};
        for(int i=0;i<6;i++){bones[i].copyFrom(source[i]);bones[i].visible=source[i].visible;shells[i].visible=outer[i].visible;}
    }
    @Override public void renderToBuffer(PoseStack p,VertexConsumer v,int light,int overlay,int tint){
        for(var q:mesh.skin){
            var bone=bones[q.bone()];
            if(!bone.visible||(q.material()==1&&!shells[q.bone()].visible))continue;
            p.pushPose();bone.translateAndRotate(p);
            emit(q,p,v,light,overlay);
            p.popPose();
        }
    }
    void shadows(PoseStack p,MultiBufferSource bs,int light){
        var v=bs.getBuffer(SHADE);int bright=Math.max(light,0x00900090);
        p.pushPose();bones[1].translateAndRotate(p);torso.set(p.last().pose());p.popPose();
        for(var q:mesh.shadows){
            int m=q.material(),i=q.hand();
            if(m==2&&lod!=0)continue;
            if(m==3&&lod==2&&i!=1&&i!=2)continue;
            if(m==6&&(lod==2||(q.link()&1)==0||(lod==1&&q.link()!=1&&q.link()!=7)))continue;
            int k=q.bone();var bone=bones[k];if(!bone.visible)continue;
            p.pushPose();bone.translateAndRotate(p);
            // The attached hand follows the same bone, even on a swing.
            if(m==6)emitLink(q,p,v,bright);
            else emit(q,p,v,bright,OverlayTexture.NO_OVERLAY);
            p.popPose();
        }
    }
    private static final float[][] COLOR={{.91f,.87f,1,.83f},{.98f,.92f,1,.61f},
      {.36f,.15f,.54f,.63f},{.13f,.069f,.20f,.89f},{.047f,.029f,.072f,.99f},
      {.51f,.22f,.78f,.93f},{.15f,.076f,.24f,.73f}};
    private void emit(NightmareMesh.Batch q,PoseStack stack,VertexConsumer v,int light,int overlay){
        var p=stack.last();var f=q.quads();int material=q.material();var c=COLOR[material];
        float sway=handSway(q); boolean headGrip=material==3&&q.bone()==0;
        for(int pos=0;pos<f.length;pos+=23)for(int i=pos+3;i<pos+23;i+=5)
            v.addVertex(p,headGrip?f[i]*1.19f:f[i],headGrip?(f[i+1]+.22f)*1.11f-.22f+sway:f[i+1]+sway,headGrip?f[i+2]+.012f:f[i+2])
            .setColor(c[0],c[1],c[2],c[3]*(material==3?f[i+4]:1)).setUv(material<2?f[i+3]:.5f,material<2?f[i+4]:.5f)
            .setOverlay(overlay).setLight(light).setNormal(p,f[pos],f[pos+1],f[pos+2]);
    }
    private float handSway(NightmareMesh.Batch q){
        return q.material()==3&&!combat?.0045f*(float)Math.sin(clock*.145f+phase+q.hand()*.9f):0; // movement stays tight to the held part
    }
    private void emitLink(NightmareMesh.Batch q,PoseStack stack,VertexConsumer v,int light){
        var p=stack.last();joint.set(p.pose());var f=q.quads();var r=rest[q.bone()];
        float w=q.link()*.10f;var color=COLOR[6];
        for(int i=0;i<f.length;i+=23){
            p.normal().transform(f[i],f[i+1],f[i+2],n);
            for(int k=i+3;k<i+23;k+=5){
                torso.transformPosition(f[k]+r[0],f[k+1]+r[1],f[k+2],a);
                joint.transformPosition(f[k],f[k+1],f[k+2],b);a.lerp(b,w);
                v.addVertex(a.x,a.y,a.z).setColor(color[0],color[1],color[2],color[3]).setUv(.5f,.5f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(n.x,n.y,n.z);
            }
        }
    }
}
