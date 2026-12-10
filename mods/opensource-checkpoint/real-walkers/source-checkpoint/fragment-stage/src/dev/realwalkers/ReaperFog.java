package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.HumanoidArm;

/** Rank VI. Original voxel shadow composition: no sewn spirits, cloth or chains. */
final class ReaperFog {
    private static final ResourceLocation WHITE=ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/undead/recovery_white.png");
    private static final RenderType FOG=RenderType.entityTranslucentCull(ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/undead/reaper_voxel_fog.png")), SOLID=RenderType.entityCutoutNoCull(WHITE);
    private static final int[][] FACE={{0,1,3,2},{4,6,7,5},{0,4,5,1},{2,3,7,6},{0,2,6,4},{1,5,7,3}};
    private static final int[][] N={{-1,0,0},{1,0,0},{0,-1,0},{0,1,0},{0,0,-1},{0,0,1}};
    private static final float[] X={-1,1,-.76f,.76f,-.30f,.30f};
    private static final float[] Z={.13f,.13f,.72f,.72f,.98f,.98f};
    private ReaperFog(){}
    static void render(PoseStack p,MultiBufferSource b,PlayerModel<?> m,LivingEntity a,int light,float time){
        if(a.isInvisible())return;
        var view=Minecraft.getInstance().cameraEntity;boolean far=view!=null&&view.distanceToSqr(a)>22*22;
        var f=b.getBuffer(FOG);float t=time*.079f+(a.getId()&31)*.31f;
        int glow=Math.max(light,0x00900090);
        p.pushPose();m.body.translateAndRotate(p);
        // Six descending banks of broad square smoke, widening below the waist.
        for(int j=0;j<6;j++){
            int count=far?3:6;
            for(int k=0;k<count;k++){
                float q=(k+.5f)/count,ph=t+j*1.7f+k*.84f;
                float sway=sin(ph)*(.27f+q*.72f),x=X[j]*(4.35f+1.95f*q)+sway,
                      y=q*24.9f-.85f+.48f*sin(ph*.88f),z=Z[j]*(2.47f+1.32f*q)+.61f+q*q*1.90f;
                float w=1.56f+.97f*q+(k%2)*.4f,h=2.91f+1.25f*q,d=1.40f+q*.82f;
                cube(f,p,x-w,y-h*.55f,z-d,x+w,y+h*.55f,z+d,.049f,.047f,.080f,.83f-q*.36f,glow);
                if(!far&&k>=2&&k%2==0){
                    float lx=(float)Math.floor((x+X[j]*1.92f)*2)*.5f, ly=(float)Math.floor((y+1.55f)*2)*.5f, lz=(float)Math.floor((z+.85f)*2)*.5f;
                    for(int cell=0;cell<3;cell++)
                        cube(f,p,lx+cell*.51f*X[j],ly+cell*.50f,lz,lx+cell*.51f*X[j]+.5f,ly+cell*.50f+.5f,lz+.5f,.12f,.082f,.177f,.39f-cell*.08f,glow);
                }
            }
        }
        // Fold across the front too. These are drifting smoke cells, not a cloth overlay;
        // dense at the shoulders, gently open at the lower hem.
        for(int side=-1;side<=1;side+=2)for(int row=0;row<(far?3:6);row++){
            float u=far?row*1.7f:row, y=1+u*3.65f+.20f*sin(t+u*.79f+side),
              x=side*(1.82f+.095f*u)+.33f*sin(t+side+u*.81f), z=-2.86f-.26f*u;
            cube(f,p,x-1.92f,y-1.39f,z-.48f,x+1.92f,y+2.95f,z+.63f,
                .033f,.029f,.062f,.93f-u*.078f,glow);
        }
        p.popPose();
        if(m.head.visible){
            p.pushPose();m.head.translateAndRotate(p);
            // Stepped hood silhouette. Eye opening is clear: no obscuring solid cloth.
            for(int side:new int[]{-1,1}){
                float off=.17f*sin(t*.92f+side);
                cube(f,p,side<0?-5.05f:3.50f,-8.24f,-3.95f+off,
                     side<0?-3.50f:5.05f,-1.08f,4.52f,.068f,.055f,.112f,.88f,glow);
                cube(f,p,side<0?-4.61f:2.54f,-8.91f,-1.35f,
                     side<0?-2.54f:4.61f,-7.71f,4.82f,.086f,.073f,.136f,.84f,glow);
            }
            cube(f,p,-3.91f,-8.67f,-4.05f,3.91f,-7.60f,4.39f,.056f,.048f,.101f,.89f,glow);
            cube(f,p,-3.77f,-7.56f,3.56f,3.77f,-1.18f,5.06f,.041f,.035f,.076f,.89f,glow);
            cube(f,p,-2.33f,-9.78f,-.24f,2.33f,-8.48f,3.91f,.079f,.062f,.126f,.74f,glow);
            p.popPose();
        }
        if(a.getMainHandItem().isEmpty()&&a.getOffhandItem().isEmpty())scythe(p,b,m,a.getMainArm(),light);
    }
    private static float sin(float x){return (float)Math.sin(x);}
    private static void scythe(PoseStack p,MultiBufferSource b,PlayerModel<?> m,HumanoidArm hand,int light){
        var arm=hand==HumanoidArm.RIGHT?m.rightArm:m.leftArm;if(!arm.visible)return;
        var v=b.getBuffer(SOLID);
        p.pushPose();m.translateToHand(hand,p);p.translate(0,.585,-.16);
        p.mulPose(Axis.XP.rotation(-arm.xRot*.58f));p.mulPose(Axis.ZP.rotationDegrees(hand==HumanoidArm.RIGHT?-25:25));
        if(hand==HumanoidArm.RIGHT)p.scale(-1,1,1);
        cube(v,p,-.39f,-17.4f,-.39f,.39f,9.6f,.39f,.21f,.154f,.17f,1,light);
        cube(v,p,-.58f,-16.7f,-.49f,.58f,-13.9f,.49f,.49f,.42f,.50f,1,light);
        cube(v,p,-.58f,-2.5f,-.49f,.58f,-.12f,.49f,.40f,.34f,.44f,1,light);
        float[] x={-.5f,2.0f,4.7f,7.5f,9.96f};
        float[] y={-17.30f,-17.02f,-16.24f,-14.80f,-12.62f};
        float[] h={2.42f,2.62f,2.28f,1.75f,.28f};
        for(int i=0;i<4;i++){
            blade(v,p,x[i],y[i],h[i],x[i+1],y[i+1],h[i+1],-.24f,light,.47f,.56f,.65f);
            blade(v,p,x[i+1],y[i+1],h[i+1],x[i],y[i],h[i],.24f,light,.33f,.39f,.49f);
            blade(v,p,x[i],y[i]+h[i]-.25f,.23f,x[i+1],y[i+1]+h[i+1]-.20f,.20f,-.26f,light,.69f,.75f,.84f);
        }
        p.popPose();
    }
    private static void blade(VertexConsumer v,PoseStack p,float a,float y,float h,float b,float z,float j,float depth,int light,float r,float g,float blue){
        var m=p.last();float sign=depth<0?-1:1;
        vertex(v,m,a,y,depth,light,r,g,blue,1,0,0,sign);vertex(v,m,b,z,depth,light,r,g,blue,1,0,0,sign);
        vertex(v,m,b,z+j,depth,light,r,g,blue,1,0,0,sign);vertex(v,m,a,y+h,depth,light,r,g,blue,1,0,0,sign);
    }
    private static void cube(VertexConsumer v,PoseStack p,float x,float y,float z,float a,float b,float c,float r,float g,float blue,float alpha,int light){
        var m=p.last();
        for(int i=0;i<6;i++){var n=N[i];float s=i==2?1.15f:i==3?.77f:1;
            for(int qi=0;qi<4;qi++){
                int k=FACE[i][qi];v.addVertex(m,((k&4)==0?x:a)/16,((k&2)==0?y:b)/16,((k&1)==0?z:c)/16)
                  .setColor(r*s,g*s,blue*s,alpha).setUv(qi==0||qi==3?0:1,qi<2?0:1)
                  .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m,n[0],n[1],n[2]);
            }
        }
    }
    private static void vertex(VertexConsumer v,PoseStack.Pose p,float x,float y,float z,int l,float r,float g,float b,float a,float nx,float ny,float nz){
        v.addVertex(p,x/16,y/16,z/16).setColor(r,g,b,a).setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(l).setNormal(p,nx,ny,nz);
    }
}
