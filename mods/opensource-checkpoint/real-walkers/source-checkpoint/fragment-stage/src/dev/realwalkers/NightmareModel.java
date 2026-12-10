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
    private static final boolean TOUCH=net.neoforged.fml.ModList.get().isLoaded("touch_n_motion");
    private final ModelPart[] bones,shells;
    private Walker footActor;
    private net.minecraft.client.model.geom.PartPose originalLeft,originalRight;
    void beginWalker(Walker actor){footActor=actor;}
    void endWalker(){
        if(originalLeft!=null) {
            leftLeg.loadPose(originalLeft);rightLeg.loadPose(originalRight);
            originalLeft=null;originalRight=null;
        }
        footActor=null;
    }
    private void groundFeet(PoseStack pose){
        if(!TOUCH||footActor==null||combat||lod==2||originalLeft!=null)return;
        FootBridge.apply(this,footActor,pose);
    }
    private static final class FootBridge {
        private static final boolean TRACE=Boolean.getBoolean("realwalkers.traceNightmareNpcFeet");
        private record Proxy(WalkerPlayerView view,int id) {}
        private static final java.util.Map<java.util.UUID,Proxy> VIEWS=new java.util.LinkedHashMap<>(32,.75f,true){
            @Override protected boolean removeEldestEntry(java.util.Map.Entry<java.util.UUID,Proxy> entry){return size()>96;}
        };
        private static net.minecraft.client.multiplayer.ClientLevel scene;
        private static long lastTraceNs;
        static void apply(NightmareModel<?> model,Walker walker,PoseStack pose){
            if(!(walker.level() instanceof net.minecraft.client.multiplayer.ClientLevel level)
               ||strm.touchnmotion.compat.ShadowPass.drawing())return;
            if(scene!=level){VIEWS.clear();scene=level;}
            var id=walker.getUUID();
            var entry=VIEWS.get(id);
            if(entry==null||entry.id()!=walker.getId()){
                entry=new Proxy(new WalkerPlayerView(level,walker),walker.getId());
                VIEWS.put(id,entry);
            }
            var view=entry.view();
            view.prepare(walker);
            if(!WalkerPlayerView.backsTrackedWalker(view))return;
            model.originalLeft=model.leftLeg.storePose();
            model.originalRight=model.rightLeg.storePose();
            var lookup=model.touchParts();
            strm.touchnmotion.footgrounding.compat.FootGrounding.recordAnimated(id,lookup);
            strm.touchnmotion.footgrounding.compat.FootGrounding.modelPose(view,pose);
            // Limit changes to feet. Keep native combat's upper-body pose and held item intact.
            strm.touchnmotion.footgrounding.compat.FootGrounding.apply(id,key->
                "left_leg".equals(key)||"right_leg".equals(key)?lookup.apply(key):null);
            if(TRACE && System.nanoTime()-lastTraceNs>300_000_000L){
                lastTraceNs=System.nanoTime();
                var l=model.originalLeft;var r=model.originalRight;
                com.mojang.logging.LogUtils.getLogger().info(
                    "Real Walkers Nightmare foot contact: id={} x={} y={} onGround={} leftY={} rightY={} leftPitch={} rightPitch={}",
                    id,walker.getX(),walker.getY(),walker.onGround(),model.leftLeg.y-l.y,model.rightLeg.y-r.y,
                    model.leftLeg.xRot-l.xRot,model.rightLeg.xRot-r.xRot);
            }
        }
    }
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
        groundFeet(p);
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
        for(var q:mesh.shadows(lod)){
            int m=q.material();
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
