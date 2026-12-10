package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

final class UndeadSix {
    private static EntityRendererProvider.Context world;
    private static Spectral wide,slim,fragmentWide,fragmentSlim;
    private static PlayerModel<Walker> soulSteve,soulAlex;
    private static final ResourceLocation STEVE=ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private static final ResourceLocation ALEX=ResourceLocation.withDefaultNamespace("textures/entity/player/slim/alex.png");
    private static final ResourceLocation WHITE=tex("recovery_white");
    private static final RenderType MATERIAL=RenderType.entityCutoutNoCull(WHITE), SMOKE=RenderType.entityTranslucent(WHITE);
    private static final int[][] FACE={{0,1,3,2},{4,6,7,5},{0,4,5,1},{2,3,7,6},{0,2,6,4},{1,5,7,3}};
    private static final int[][] N={{-1,0,0},{1,0,0},{0,-1,0},{0,1,0},{0,0,-1},{0,0,1}};
    private static ResourceLocation tex(String name){return ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/undead/"+name+".png");}
    static boolean render(EntityRendererProvider.Context context,Walker w,float yaw,float partial, PoseStack pose,MultiBufferSource bs,int light){
        int stage=SharedCharacterProfile.read(w).undeadStage(); if(stage<3||stage>6)return false;
        if(world!=context){
            world=context; wide=new Spectral(context,false,false); slim=new Spectral(context,true,false);
            fragmentWide=new Spectral(context,false,true);fragmentSlim=new Spectral(context,true,true);
            soulSteve=renderModel(context,false,false);soulAlex=renderModel(context,true,false);
        }
        boolean useSlim=UndeadLook.slim(w.getUUID());
        var r=stage==3?(useSlim?fragmentSlim:fragmentWide):(useSlim?slim:wide);
        pose.pushPose();
        if(stage==3||stage==4)pose.translate(0,(stage==3?.27:.11)+Math.sin((w.tickCount+partial)*.11+w.getId())*.034,0);
        r.render(w,yaw,partial,pose,bs,light);pose.popPose();return true;
    }
    private static final class Spectral extends MobRenderer<Walker,PlayerModel<Walker>> {
        private final boolean slim;
        Spectral(EntityRendererProvider.Context context, boolean slim,boolean broken){
            super(context,renderModel(context,slim,broken),.25f);
            this.slim=slim;
            addLayer(new ItemInHandLayer<>(this,context.getItemInHandRenderer()));
            addLayer(new RenderLayer<Walker,PlayerModel<Walker>>(this){
                @Override public void render(PoseStack p,MultiBufferSource b,int light,Walker w,float s,float a,float pt,float age,float y,float pitch){
                    var m=getParentModel();
                    if(w.isInvisible())return;
                    if(w.undeadStage()==4)nightmareArmor(p,b,m,w,light,age);
                    if(w.undeadStage()==5)tetheredSouls(p,b,m,w,light,age);
                    if(w.undeadStage()==6){shade(p,b,m,w,light,age,true);if(!holding(w,RestoredUndeadItems.SCYTHE.get()))scythe(p,b,m,light);}
                }
            });
        }
        @Override protected RenderType getRenderType(Walker w,boolean visible,boolean translucent,boolean outline){
            if(visible&&w.undeadStage()==3)return RenderType.entityTranslucentCull(getTextureLocation(w));
            if(visible&&(w.undeadStage()==4||w.undeadStage()==6))return RenderType.entityTranslucent(getTextureLocation(w));
            return super.getRenderType(w,visible,translucent,outline);
        }
        @Override public ResourceLocation getTextureLocation(Walker w){
            if(w.undeadStage()==3)return slim?ALEX:STEVE;
            return tex("recovery_"+w.undeadStage()+(slim?"_slim":"_wide"));
        }
    }
    private static PlayerModel<Walker> renderModel(EntityRendererProvider.Context context,boolean slim,boolean broken){
        var root=context.bakeLayer(slim?ModelLayers.PLAYER_SLIM:ModelLayers.PLAYER);
        return broken ? new IntactGhostModel(root,slim) : new PlayerModel<>(root,slim);
    }
    private static boolean holding(Walker w,net.minecraft.world.item.Item item){return w.getMainHandItem().is(item)||w.getOffhandItem().is(item);}
    // The nightmare carries its grasp as armor, not as detached grab effects.
    // One pixel is one modelling unit; keep ornaments clear of the player's face and arm joints.
    private static void nightmareArmor(PoseStack p,MultiBufferSource b,PlayerModel<Walker> m,Walker actor,int light,float age){
        var v=b.getBuffer(MATERIAL);
        float breathe=.13f*(float)Math.sin(age*.075f+actor.getId()*.39f);
        p.pushPose();m.body.translateAndRotate(p);
        // Palm behind the ribs; the two lower fingertips turn forward and lock over the waist.
        cube(v,p,-4,1,2.03f,4,10,3.05f,.10f,1,light);
        for(int side:new int[]{-1,1}){
            p.pushPose();p.scale(side,1,1);
            cube(v,p,2,2,-2.36f,4,5,-1.96f,.135f,1,light);
            cube(v,p,2,5,-2.92f,4,8,-1.96f,.113f,1,light);
            cube(v,p,0,7,-3.04f,3,8,-1.96f,.128f,1,light);
            cube(v,p,1,9,-2.90f,4,10,-1.96f,.092f,1,light);
            p.popPose();
        }
        p.popPose();
        p.pushPose();m.head.translateAndRotate(p);
        p.translate(0,breathe/16,0);
        // Back of the hand is a slim occipital plate; curled fingers read as a crown.
        cube(v,p,-4,-7,4.03f,4,-1,5.02f,.12f,1,light);
        cube(v,p,-4,-8.75f,1.4f,4,-7.96f,5.02f,.105f,1,light);
        for(int side:new int[]{-1,1}){
            p.pushPose();p.scale(side,1,1);
            cube(v,p,4.03f,-7,0,5.0f,-3,4,.098f,1,light);
            cube(v,p,3,-8.73f,0,5,-7.96f,2,.146f,1,light);
            cube(v,p,2,-9.65f,0,3,-7.96f,1,.135f,1,light);
            p.popPose();
        }
        p.popPose();
    }
    private static void shade(PoseStack p,MultiBufferSource b,PlayerModel<Walker> m,Walker actor,int light,float age,boolean death){
        var v=b.getBuffer(SMOKE);
        p.pushPose();m.body.translateAndRotate(p);
        float clock=age*.16f+actor.getId()*.27f;
        int count=death?49:16;
        for(int i=0;i<count;i++){
            float h=(i%9)/8f;
            float a=(float)(i*.731+Math.sin(clock+i)*.17);
            float radius=(death?5.5f:4.22f)+h*h*(death?3.28f:1.5f);
            float x=(float)Math.sin(a)*radius+.83f*(float)Math.sin(clock-h*1.1+i*.39);
            float z=(float)Math.cos(a)*(radius*.69f)+h*h*(death?1.55f:0);
            float y=h*(death?24:17)+(float)Math.sin(clock-i*.61)*.82f;
            float w=(death?2.35f:1.57f)+(i%3)*.37f;
            cube(v,p,x-w/2,y,z-w/2,x+w/2,y+w*(death?1.48f:1.1f),z+w/2,death?.075f:.15f,death?.66f:.34f,light);
        }
        p.popPose();
        if(death){
            p.pushPose();m.head.translateAndRotate(p);
            for(int i=0;i<12;i++){
                float a=.525f*i, x=(float)Math.sin(a)*4.1f,z=(float)Math.cos(a)*3.9f;
                if(z<-.8f&&Math.abs(x)<3.8f)continue;
                float y=-7.3f+(i%3)*1.3f;
                cube(v,p,x-1.17f,y-1.5f,z-1.10f,x+1.17f,y+3.5f,z+1.10f,.07f,.70f,light);
            }
            p.popPose();
        }
    }
    // The soul cage itself is an independent held item. These are the two tethers on the coat.
    private static void tetheredSouls(PoseStack p,MultiBufferSource b,PlayerModel<Walker> parent,Walker actor,int light,float age){
        for(int i=0;i<2;i++){
            boolean alex=i==1;
            float side=alex?1:-1, t=age*.075f+actor.getId()*.37f+i*2.4f;
            float x=side*(.49f+.083f*(float)Math.sin(t*1.18f));
            float y=.03f+.13f*(float)Math.sin(t*.98f);
            float z=.46f+.10f*(float)Math.cos(t*.89f);
            p.pushPose();parent.body.translateAndRotate(p);
            var links=b.getBuffer(MATERIAL);
            // Short tapered arc keeps each chain on its own side, outside both arm sweeps.
            for(int n=1;n<=7;n++){
                float u=n/8f, v=1-u;
                float px=(side*.17f*v+x*u)*16, py=(.23f*v+(y+.14f)*u+.10f*4*u*v)*16, pz=(.14f*v+z*u)*16;
                float xs=(n%2==0?.34f:.19f), zs=(n%2==0?.19f:.34f);
                cube(links,p,px-xs,py-.16f,pz-zs,px+xs,py+.16f,pz+zs,.32f,1,light);
            }
            var soul=alex?soulAlex:soulSteve;
            soul.setAllVisible(true);
            soul.head.yRot=.37f*(float)Math.sin(t*.84f+i);soul.head.xRot=.15f*(float)Math.cos(t*1.22f);
            soul.hat.copyFrom(soul.head);
            soul.rightArm.xRot=-.30f+.17f*(float)Math.sin(t*1.32f+.4f);
            soul.leftArm.xRot=-.27f+.14f*(float)Math.cos(t*1.48f);
            soul.rightArm.zRot=.14f;soul.leftArm.zRot=-.14f;
            soul.rightLeg.xRot=.12f*(float)Math.sin(t*1.1f);soul.leftLeg.xRot=-soul.rightLeg.xRot;
            soul.rightSleeve.copyFrom(soul.rightArm);soul.leftSleeve.copyFrom(soul.leftArm);
            soul.rightPants.copyFrom(soul.rightLeg);soul.leftPants.copyFrom(soul.leftLeg);
            p.translate(x,y,z);p.mulPose(com.mojang.math.Axis.YP.rotation(side*.33f+.24f*(float)Math.sin(t)));
            p.mulPose(com.mojang.math.Axis.ZP.rotation(.095f*(float)Math.cos(t*1.05f)));
            p.scale(.29f,.29f,.29f);
            soul.renderToBuffer(p,b.getBuffer(RenderType.entityTranslucent(alex?ALEX:STEVE)),Math.max(light,0x00A000A0),
                OverlayTexture.NO_OVERLAY,0xAAA0D9F2);
            p.popPose();
        }
    }
    private static void cage(PoseStack p,MultiBufferSource b,PlayerModel<Walker> m,int light,float age){
        var v=b.getBuffer(MATERIAL);
        p.pushPose();m.leftArm.translateAndRotate(p);p.translate(.052,.61,-.01);
        p.mulPose(com.mojang.math.Axis.XP.rotation(-m.leftArm.xRot+.12f*(float)Math.sin(age*.21)));
        cube(v,p,-.45f,-1.1f,-.38f,.45f,1.5f,.38f,.47f,1,light);
        cube(v,p,-2.9f,1.4f,-2.25f,2.9f,1.9f,2.25f,.42f,1,light);
        cube(v,p,-2.9f,6.3f,-2.25f,2.9f,6.85f,2.25f,.42f,1,light);
        for(int side:new int[]{-1,1})for(int back:new int[]{-1,1}){
            float x=side*2.48f,z=back*1.89f;
            cube(v,p,x-.27f,1.75f,z-.26f,x+.27f,6.35f,z+.26f,.48f,1,light);
        }
        for(int i=0;i<2;i++){
            float x=i==0?-1.05f:1.03f, y=3.2f+.22f*(float)Math.sin(age*.19+i);
            float wt=i==0?.60f:.49f;
            cube(v,p,x-wt,y-.53f,-.48f,x+wt,y+.50f,.48f,.83f,1,0x00E000E0);
            cube(v,p,x-.48f,y+.5f,-.31f,x+.48f,y+1.39f,.32f,i==0?.55f:.61f,1,light);
            for(int j:new int[]{-1,1}){
                cube(v,p,x+j*.61f-.146f,y+.5f,-.25f,x+j*.61f+.146f,y+1.46f,.26f,.62f,1,light);
                cube(v,p,x+j*.24f-.16f,y+1.40f,-.24f,x+j*.24f+.16f,y+2.31f,.24f,.54f,1,light);
            }
            cube(v,p,x-.067f,1.95f,-.067f,x+.067f,y-.56f,.067f,.58f,1,0x00D000D0);
        }
        p.popPose();
    }
    private static void scythe(PoseStack p,MultiBufferSource b,PlayerModel<Walker> m,int light){
        var v=b.getBuffer(MATERIAL);
        p.pushPose();m.rightArm.translateAndRotate(p);p.translate(-.067,.59,-.01);
        p.mulPose(com.mojang.math.Axis.XP.rotation(-m.rightArm.xRot*.94f));
        cube(v,p,-.36f,-17,-.31f,.36f,9,.31f,.26f,1,light);
        cube(v,p,-.65f,-16.9f,-.44f,4.2f,-15.25f,.44f,.55f,1,light);
        cube(v,p,3.8f,-16.5f,-.36f,7.95f,-14.82f,.34f,.55f,1,light);
        cube(v,p,7.2f,-15.58f,-.34f,9.85f,-13.48f,.34f,.48f,1,light);
        cube(v,p,9.52f,-14.28f,-.25f,10.68f,-12.3f,.25f,.49f,1,light);
        p.popPose();
    }
    private static void cube(VertexConsumer v,PoseStack p,float x,float y,float z,float x1,float y1,float z1,float g,float alpha,int light){
        var q=p.last();
        for(int s=0;s<6;s++){
            float k=g*(s==2?1.13f:s==3?.70f:s<2?.87f:1f);var n=N[s];
            for(int i:FACE[s])v.addVertex(q,((i&4)==0?x:x1)/16,((i&2)==0?y:y1)/16,((i&1)==0?z:z1)/16)
                .setColor(k*.91f,k*.95f,k,alpha).setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(q,n[0],n[1],n[2]);
        }
    }
}
