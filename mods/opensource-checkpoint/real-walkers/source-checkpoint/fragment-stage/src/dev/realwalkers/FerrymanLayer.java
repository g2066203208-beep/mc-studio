package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Vector3f;

/** Rank V. Two vanilla-profile soul puppets and one actual registered held-item cage. */
final class FerrymanLayer {
    private static final ResourceLocation STEVE=ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final ResourceLocation ALEX=ResourceLocation.withDefaultNamespace("textures/entity/player/slim/alex.png");
    private static final RenderType CHAIN=RenderType.entityCutoutNoCull(ResourceLocation.withDefaultNamespace("textures/block/chain.png"));
    private static final RenderType METAL=RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/undead/recovery_white.png"));
    private static EntityModelSet owner;
    private static PlayerModel<LivingEntity> steve,alex;
    private static final Vector3f DIRECTION=new Vector3f();
    private static final int[][] FACES={{0,1,3,2},{4,6,7,5},{0,4,5,1},{2,3,7,6},{0,2,6,4},{1,5,7,3}};
    private static final int[][] NORMAL={{-1,0,0},{1,0,0},{0,-1,0},{0,1,0},{0,0,-1},{0,0,1}};
    private FerrymanLayer(){}
    static void render(PoseStack p,MultiBufferSource b,PlayerModel<?> host,LivingEntity actor,int light,float age){
        if(actor.isInvisible())return;
        var models=Minecraft.getInstance().getEntityModels();
        if(models!=owner){owner=models;steve=new PlayerModel<>(models.bakeLayer(ModelLayers.PLAYER),false);alex=new PlayerModel<>(models.bakeLayer(ModelLayers.PLAYER_SLIM),true);}
        var view=Minecraft.getInstance().cameraEntity;
        boolean far=view!=null&&view.distanceToSqr(actor)>18*18;
        for(int i=0;i<2;i++){
            boolean thin=i==0;float side=thin?-1:1,t=age*.065f+i*2.45f+(actor.getUUID().hashCode()&127)*.04f;
            float x=side*(.76f+.075f*sin(t*1.13f));
            float y=-.19f+.075f*sin(t)+(thin?-.055f:.055f);
            float z=.24f+.065f*cos(t*.86f);
            float scale=thin?.285f:.305f;
            p.pushPose();host.body.translateAndRotate(p);
            float bx=side*.22f,by=.59f,bz=.102f;
            tether(p,b.getBuffer(CHAIN),light,bx,by,bz,x,y+11.5f*scale/16,z-.032f,far?4:8,t);
            PlayerModel<LivingEntity> soul=thin?alex:steve;
            soul.setAllVisible(true);
            soul.head.yRot=.48f*sin(t*.77f);soul.head.xRot=.13f*cos(t*1.19f);
            soul.head.zRot=.063f*sin(t*.46f);soul.hat.copyFrom(soul.head);
            soul.rightArm.xRot=-.155f-.21f*sin(t*1.35f+.9f);
            soul.leftArm.xRot=-.20f+.17f*sin(t*1.29f+.3f);
            soul.rightArm.zRot=.19f+.083f*cos(t*.95f);soul.leftArm.zRot=-.17f-.07f*cos(t*.89f+.3f);
            soul.rightLeg.xRot=.23f*sin(t*1.03f+.45f);soul.leftLeg.xRot=-.18f*sin(t*1.08f+.85f);
            soul.rightLeg.zRot=.04f;soul.leftLeg.zRot=-.04f;
            soul.rightSleeve.copyFrom(soul.rightArm);soul.leftSleeve.copyFrom(soul.leftArm);
            soul.rightPants.copyFrom(soul.rightLeg);soul.leftPants.copyFrom(soul.leftLeg);
            p.translate(x,y,z);p.mulPose(Axis.YP.rotation(-side*.24f+.30f*sin(t*.69f)));
            p.mulPose(Axis.ZP.rotation(.09f*cos(t)));p.scale(scale,scale,scale);
            soul.renderToBuffer(p,b.getBuffer(RenderType.entityTranslucentCull(thin?ALEX:STEVE)),Math.max(light,0x00C000C0),
                OverlayTexture.NO_OVERLAY,0xC7AFDCED);
            p.popPose();
        }
        // Render visibly held props on the posed hand. Equipped item remains under ItemInHandLayer.
        var cage=RestoredUndeadItems.CAGE.get();
        if(!actor.getMainHandItem().is(cage)&&!actor.getOffhandItem().is(cage)){
            var hand=actor.getMainArm().getOpposite();
            if((hand==HumanoidArm.LEFT?host.leftArm:host.rightArm).visible)
                showCage(p,b,host,hand,light,age);
        }
    }
    private static float sin(float f){return (float)Math.sin(f);}
    private static float cos(float f){return (float)Math.cos(f);}
    // Same cutout texture and 45-degree crossed planes as minecraft:block/chain.
    private static void tether(PoseStack p,VertexConsumer v,int light,float ax,float ay,float az,float bx,float by,float bz,int n,float time){
        float px=ax,py=ay,pz=az;
        float droop=.12f+.012f*sin(time*.83f);
        for(int i=1;i<=n;i++){
            float t=i/(float)n,curve=4*t*(1-t);
            float x=ax+(bx-ax)*t,y=ay+(by-ay)*t+curve*droop,z=az+(bz-az)*t+.047f*curve;
            DIRECTION.set(x-px,y-py,z-pz);float len=DIRECTION.length();
            if(len>.001f){
                p.pushPose();p.translate(px,py,pz);
                p.mulPose(new org.joml.Quaternionf().rotationTo(0,1,0,DIRECTION.x/len,DIRECTION.y/len,DIRECTION.z/len));
                p.mulPose(Axis.YP.rotationDegrees(45));
                float w=.0185f,span=(i%(n/4)==0?1f:.5f);
                chainQuad(v,p,w,len,0,3f/16,span,light);
                p.mulPose(Axis.YP.rotationDegrees(90));chainQuad(v,p,w,len,3f/16,6f/16,span,light);
                p.popPose();
            }
            px=x;py=y;pz=z;
        }
    }
    private static void chainQuad(VertexConsumer v,PoseStack p,float w,float len,float u,float u2,float v2,int light){
        var m=p.last();
        v.addVertex(m,-w,0,0).setColor(-1).setUv(u,0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m,0,0,1);
        v.addVertex(m,w,0,0).setColor(-1).setUv(u2,0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m,0,0,1);
        v.addVertex(m,w,len,0).setColor(-1).setUv(u2,v2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m,0,0,1);
        v.addVertex(m,-w,len,0).setColor(-1).setUv(u,v2).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m,0,0,1);
    }
    private static void showCage(PoseStack p,MultiBufferSource b,PlayerModel<?> host,HumanoidArm hand,int light,float age){
        var arm=hand==HumanoidArm.LEFT?host.leftArm:host.rightArm;
        var v=b.getBuffer(METAL);
        p.pushPose();host.translateToHand(hand,p);
        p.translate((hand==HumanoidArm.LEFT?1:-1)*.033,.615,-.18);
        p.mulPose(Axis.XP.rotation(-arm.xRot+.11f*sin(age*.19f)));
        // Iron base and top, open bars, top carrying loop, a chest-height latch.
        box(v,p,-2.9f,2,-2.7f,2.9f,2.58f,2.7f,0xFF343942,light);
        box(v,p,-3.0f,8.1f,-2.8f,3.0f,8.72f,2.8f,0xFF282D36,light);
        box(v,p,-2.37f,1.58f,-2.18f,2.37f,2.14f,2.18f,0xFF3E4349,light);
        for(int x:new int[]{-1,1})for(int z:new int[]{-1,1})
            box(v,p,x*2.62f-.22f,2.48f,z*2.37f-.22f,x*2.62f+.22f,8.15f,z*2.37f+.22f,0xFF3E434A,light);
        for(int i:new int[]{-1,1})for(int o:new int[]{-1,1}){
            box(v,p,i*.84f-.12f,2.55f,o*2.41f-.12f,i*.84f+.12f,8.23f,o*2.41f+.12f,0xFF49535A,light);
            box(v,p,o*2.46f-.12f,2.55f,i*.85f-.12f,o*2.46f+.12f,8.23f,i*.85f+.12f,0xFF49535A,light);
        }
        for(int side:new int[]{-1,1})box(v,p,side*.89f-.19f,.21f,-.20f,side*.89f+.19f,1.92f,.20f,0xFF46515A,light);
        box(v,p,-1.09f,0,-.23f,1.09f,.33f,.23f,0xFF4E5963,light);
        box(v,p,1.58f,4.64f,-2.76f,2.24f,5.46f,-2.51f,0xFF827355,light);
        float y=.30f*sin(age*.14f);int glow=0x00F000F0;
        box(v,p,-.76f,3.32f+y,-.56f,.76f,4.71f+y,.56f,0xFFC6F4FF,glow);
        box(v,p,-.59f,4.78f+y,-.36f,.59f,6.18f+y,.36f,0xFF79D3ED,glow);
        for(int i:new int[]{-1,1}){
            box(v,p,i*.83f-.17f,4.84f+y,-.25f,i*.83f+.17f,5.9f+y,.25f,0xFF80D9F5,glow);
            box(v,p,i*.27f-.16f,6.19f+y,-.24f,i*.27f+.16f,6.86f+y,.24f,0xFFA3E4FA,glow);
        }
        p.popPose();
    }
    private static void box(VertexConsumer v,PoseStack p,float x,float y,float z,float a,float b,float c,int rgba,int light){
        var m=p.last();
        for(int f=0;f<6;f++){
            var n=NORMAL[f];for(int q:FACES[f])
              v.addVertex(m,((q&4)==0?x:a)/16,((q&2)==0?y:b)/16,((q&1)==0?z:c)/16)
               .setColor(rgba).setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m,n[0],n[1],n[2]);
        }
    }
}
