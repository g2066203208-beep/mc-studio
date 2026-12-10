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
        attire(p,b,host,actor,light,age);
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
            float bx=side*.282f,by=.59f,bz=.151f;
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
    /** F10: pointed hood and fitted dark long robe. F01: pale blue pleated inset. */
    private static void attire(PoseStack p,MultiBufferSource b,PlayerModel<?> host,LivingEntity actor,int light,float age){
        var v=b.getBuffer(METAL);
        final int night=0xFF292B40,shadow=0xFF1A2231,fold=0xFF37415A,rim=0xFF53788B,linen=0xFFB5CFD1,lining=0xFF7193A8;
        p.pushPose();host.head.translateAndRotate(p);
        if(host.head.visible){
            box(v,p,-4.54f,-8.44f,-3.82f,4.54f,-7.89f,4.58f,fold,light);
            box(v,p,-3.88f,-8.82f,-2.62f,3.88f,-8.39f,4.17f,night,light);
            box(v,p,-2.52f,-9.11f,-.26f,2.52f,-8.8f,3.94f,shadow,light);
            box(v,p,-4.59f,-8.40f,3.91f,4.59f,-.82f,4.72f,shadow,light);
            for(int k:new int[]{-1,1}){
                p.pushPose();p.scale(k,1,1);
                box(v,p,3.83f,-8.42f,-3.94f,4.56f,-3.05f,4.19f,night,light);
                box(v,p,3.92f,-3.19f,-2.80f,4.67f,-.43f,4.31f,fold,light);
                box(v,p,3.86f,-8.07f,-4.00f,4.17f,-2.95f,-3.87f,rim,light);
                p.popPose();
            }
        }
        p.popPose();
        if(host.body.visible){
            p.pushPose();host.body.translateAndRotate(p);
            // Fitted coat, shoulder capelet and visibly split lapels.
            box(v,p,-4.28f,-.02f,-2.31f,4.28f,10.63f,2.45f,night,light);
            box(v,p,-3.6f,.28f,2.32f,3.6f,7.73f,2.60f,shadow,light);
            box(v,p,-3.56f,.60f,-2.48f,3.56f,1.48f,-2.23f,fold,light);
            float breeze=.12f*sin(age*.11f+(actor.getId()&7));
            for(int k:new int[]{-1,1}){
                p.pushPose();p.scale(k,1,1);
                box(v,p,2.15f,.03f,-2.24f,4.82f,1.69f,2.64f,fold,light);
                box(v,p,4.14f,.38f,-1.88f,5.16f,1.44f,1.98f,night,light);
                box(v,p,1.0f,1.19f,-2.59f,3.05f,3.09f,-2.30f,rim,light);
                box(v,p,.55f,2.91f,-2.60f,2.53f,5.14f,-2.28f,fold,light);
                box(v,p,.26f,4.97f,-2.61f,1.84f,7.31f,-2.28f,lining,light);
                box(v,p,3.93f,8.40f,1.78f,4.91f,10.57f,2.81f,0xFF777058,light);
                // Lower panels flare away from shins. Keep front split so the gait can still be read.
                float leg=k<0?host.rightLeg.xRot:host.leftLeg.xRot;
                float drag=Math.clamp(leg,-.60f,.60f)*1.25f;
                panel(v,p,.67f,3.84f,10.11f,-2.56f,.87f,5.12f,23.7f,-3.17f+drag*.60f,night,light);
                panel(v,p,1.1f,2.17f,10.53f,-2.59f,1.37f,3.17f,23.12f,-3.26f+drag*.60f,k<0?lining:linen,light);
                panel(v,p,.69f,3.84f,10.94f,2.50f,.79f,5.09f,23.78f,3.78f+breeze+Math.max(0,drag),shadow,light);
                panel(v,p,3.16f,3.99f,10.9f,2.55f,3.68f,5.03f,22.55f,3.82f+breeze+Math.max(0,drag),lining,light);
                flank(v,p,4.22f,10.45f,-2.49f,2.56f,5.14f,22.64f,-3.15f+drag*.6f,3.77f+breeze+Math.max(0,drag),fold,light);
                p.popPose();
            }
            box(v,p,-4.45f,8.93f,-2.59f,4.45f,10.12f,2.74f,shadow,light);
            box(v,p,-.74f,8.92f,-2.75f,.74f,10.15f,-2.6f,0xFF887B61,light);
            p.popPose();
        }
        // Two clothed arms, their original hands and held cage remain unobstructed.
        boolean slim=actor instanceof net.minecraft.client.player.AbstractClientPlayer player ?
          player.getSkin().model()==net.minecraft.client.resources.PlayerSkin.Model.SLIM : UndeadLook.slim(actor.getUUID());
        for(int i=0;i<2;i++){
            var arm=i==0?host.rightArm:host.leftArm;
            if(!arm.visible)continue;
            float min=i==0?(slim?-2.36f:-3.35f):-1.35f,max=i==0?1.35f:(slim?2.35f:3.35f);
            p.pushPose();arm.translateAndRotate(p);
            box(v,p,min,-2.26f,-2.28f,max,7.44f,2.28f,night,light);
            box(v,p,min-.06f,6.26f,-2.39f,max+.06f,7.60f,2.4f,lining,light);
            box(v,p,min,1.65f,-2.42f,max,2.6f,-2.28f,fold,light);
            p.popPose();
        }
    }
    private static void panel(VertexConsumer v,PoseStack p,float l,float r,float y,float z,float ll,float rr,float yy,float zz,int c,int light){
        var m=p.last();
        vertex(v,m,l,y,z,c,light,0,0,-1);vertex(v,m,r,y,z,c,light,0,0,-1);
        vertex(v,m,rr,yy,zz,c,light,0,0,-1);vertex(v,m,ll,yy,zz,c,light,0,0,-1);
    }
    private static void flank(VertexConsumer v,PoseStack p,float x,float y,float front,float back,float xx,float yy,float ff,float bb,int c,int light){
        var m=p.last();vertex(v,m,x,y,front,c,light,1,0,0);vertex(v,m,x,y,back,c,light,1,0,0);
        vertex(v,m,xx,yy,bb,c,light,1,0,0);vertex(v,m,xx,yy,ff,c,light,1,0,0);
    }
    private static void vertex(VertexConsumer v,PoseStack.Pose p,float x,float y,float z,int c,int light,float nx,float ny,float nz){
        v.addVertex(p,x/16,y/16,z/16).setColor(c).setUv(.5f,.5f)
          .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p,nx,ny,nz);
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
