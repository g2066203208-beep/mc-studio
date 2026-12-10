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
    private static final RenderType WOVEN=RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/undead/ferryman_weave.png"));
    private static final RenderType METAL=RenderType.entityCutoutNoCull(ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/undead/recovery_white.png"));
    private static EntityModelSet owner;
    private static net.minecraft.world.item.ItemStack carriedCage;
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
            float x=side*(.963f+.077f*sin(t*1.13f));
            float y=-.171f+.076f*sin(t)+(thin?-.046f:.073f);
            float z=.27f+.081f*cos(t*.86f);
            float scale=thin?.447f:.465f;
            p.pushPose();host.body.translateAndRotate(p);
            float bx=side*.282f,by=.59f,bz=.151f;
            tether(p,b.getBuffer(CHAIN),light,bx,by,bz,x,y+11.5f*scale/16,z-.032f,far?4:8,t);
            PlayerModel<LivingEntity> soul=thin?alex:steve;
            soul.setAllVisible(true);
            soul.head.yRot=.53f*sin(t*.73f+.55f);soul.head.xRot=.19f*cos(t*1.07f);
            soul.head.zRot=.10f*sin(t*.41f);soul.hat.copyFrom(soul.head);
            soul.rightArm.xRot=-.60f-.24f*sin(t*1.25f+.55f);
            soul.leftArm.xRot=-.52f-.20f*sin(t*1.27f+.85f);
            soul.rightArm.zRot=.37f+.12f*cos(t*1.27f);soul.leftArm.zRot=-.36f-.11f*cos(t*1.29f+.23f);
            // Both legs trail the float together, rather than alternating ground footfalls.
            soul.rightLeg.xRot=.27f+.11f*sin(t*.77f+.7f);soul.leftLeg.xRot=.23f+.105f*sin(t*.73f+.95f);
            soul.rightLeg.zRot=.06f;soul.leftLeg.zRot=-.05f;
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
            if(actor.getOffhandItem().isEmpty()&&(hand==HumanoidArm.LEFT?host.leftArm:host.rightArm).visible)
                showCage(p,b,host,actor,hand,light);
        }
    }
    private static void attire(PoseStack p,MultiBufferSource b,PlayerModel<?> host,LivingEntity actor,int light,float age){
        boolean slim=actor instanceof net.minecraft.client.player.AbstractClientPlayer player
            ? player.getSkin().model()==net.minecraft.client.resources.PlayerSkin.Model.SLIM : UndeadLook.slim(actor.getUUID());
        FerrymanSoftCloth.draw(p,b.getBuffer(WOVEN),host,light,age,actor.getId(),slim);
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
    private static void showCage(PoseStack p,MultiBufferSource b,PlayerModel<?> host,LivingEntity actor,HumanoidArm hand,int light){
        // Go through the native item model manager: atlas, override packs, and transforms
        // are now the same as when the cage is actually equipped in the player's off hand.
        if(carriedCage==null)carriedCage=new net.minecraft.world.item.ItemStack(RestoredUndeadItems.CAGE.get());
        boolean left=hand==HumanoidArm.LEFT;
        p.pushPose();host.translateToHand(hand,p);
        p.mulPose(Axis.XP.rotationDegrees(-90));p.mulPose(Axis.YP.rotationDegrees(180));
        p.translate((left?-1:1)/16f,.125f,-.625f);
        Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer().renderItem(actor,carriedCage,
          left?net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND:net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
          left,p,b,Math.max(light,0x00A000A0));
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
