package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Original fox mesh. Separate ears and a continuous seven-control tail follow the native pose.
 *  No third-party models, animation keys, skins, or runtime dependencies are embedded. */
final class FoxSoftRig {
    private static final RenderType MAT=RenderType.entityCutoutNoCull(
        ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/lineage/pigment.png"));
    private static final int SIDES=9, RINGS=15;
    private static final float[] WIDTH={.057f,.098f,.148f,.173f,.154f,.102f,.018f};
    private static final float[] LENGTH={0,.13f,.28f,.43f,.59f,.73f,.86f};
    private static final float[] HEIGHT={0,.034f,.10f,.16f,.16f,.11f,.058f};
    private static final float[] EAR_WIDTH={.103f,.10f,.084f,.053f,.013f};
    private static final float[] EAR_DEPTH={.070f,.068f,.053f,.035f,.010f};
    private static final int COPPER=0xb66a45, SHADOW=0x805141, CREAM=0xf7e1c8, INNER=0xd79d8f, EDGE=0x5a3f42;
    private FoxSoftRig(){}
    static void render(HumanoidModel<?> model,PoseStack ps,MultiBufferSource buffers,int light,
                       float age,float stride,float speed,float glance,boolean crouched){
        var v=buffers.getBuffer(MAT);
        float gait=Mth.clamp(speed*2.2f,0,1), phase=stride*.72f, look=Mth.clamp(glance/45,-1,1);
        float t=age*.19f;
        for(int d:new int[]{-1,1}){
            float flick=Mth.sin(age*.13f+d*1.7f);
            flick=4.5f*Math.max(0,flick*flick*flick*flick*flick);
            ps.pushPose();model.head.translateAndRotate(ps);ps.translate(d*.164,-.43,.018);
            ps.mulPose(Axis.ZP.rotationDegrees(d*(17+5*gait+flick)+look*4));
            ps.mulPose(Axis.YP.rotationDegrees(d*(8+flick)+look*11));
            ps.mulPose(Axis.XP.rotationDegrees(8+crouch(crouched)*16-gait*9
                +4*Mth.sin(phase+d*.7f)*gait));
            ear(ps,v,light,d);
            ps.popPose();
        }
        ps.pushPose();model.body.translateAndRotate(ps);ps.translate(0,.58,.129);
        // Continuous skin across seven shaping controls. The wave travels base-first rather than
        // moving the whole tail as a rigid stick; running blends over the idle motion.
        tail(ps,v,light,t,phase,gait,look,crouched);
        ps.popPose();
    }
    private static float crouch(boolean b){return b?1:0;}
    private static void ear(PoseStack ps,VertexConsumer v,int light,int side){
        for(int j=0;j<EAR_WIDTH.length-1;j++)for(int k=0;k<SIDES;k++){
            earVertex(v,ps,light,j,k,side);earVertex(v,ps,light,j+1,k,side);
            earVertex(v,ps,light,j+1,k+1,side);earVertex(v,ps,light,j,k+1,side);
        }
    }
    private static void earVertex(VertexConsumer v,PoseStack ps,int light,int j,int k,int side){
        float y=j/(float)(EAR_WIDTH.length-1);
        float angle=k*(float)Math.PI*2/SIDES,s=Mth.sin(angle),c=Mth.cos(angle);
        int shade=j==EAR_WIDTH.length-1?EDGE:s<-.64f&&j>0?INNER:s>.68f?SHADOW:COPPER;
        vertex(v,ps,light,shade,EAR_WIDTH[j]*c+side*.066f*y*y,-.256f*y,
            EAR_DEPTH[j]*s+.032f*y*y,c,-.28f,s);
    }
    private static void tail(PoseStack ps,VertexConsumer v,int light,float t,float pace,float gait,float turn,boolean crouched){
        for(int j=0;j<RINGS-1;j++)for(int k=0;k<SIDES;k++){
            tailVertex(v,ps,light,j,k,t,pace,gait,turn,crouched);
            tailVertex(v,ps,light,j+1,k,t,pace,gait,turn,crouched);
            tailVertex(v,ps,light,j+1,k+1,t,pace,gait,turn,crouched);
            tailVertex(v,ps,light,j,k+1,t,pace,gait,turn,crouched);
        }
    }
    private static float sample(float[] a,float t){
        float step=t*(a.length-1);int i=Math.min(a.length-2,(int)step);float f=step-i;
        int j0=Math.max(0,i-1),j3=Math.min(a.length-1,i+2);
        float p0=a[j0],p1=a[i],p2=a[i+1],p3=a[j3],f2=f*f;
        return .5f*((2*p1)+(-p0+p2)*f+(2*p0-5*p1+4*p2-p3)*f2+(-p0+3*p1-3*p2+p3)*f2*f);
    }
    private static void tailVertex(VertexConsumer v,PoseStack ps,int light,int j,int k,float t,float phase,
                                   float gait,float turn,boolean crouched){
        float s=j/(float)(RINGS-1), a=k*(float)Math.PI*2/SIDES,c=Mth.cos(a),n=Mth.sin(a);
        float wave=(1-gait)*.108f*Mth.sin(t-s*2.8f)+gait*.182f*Mth.sin(phase-s*3.85f);
        float cx=s*(wave+turn*.048f), cy=sample(HEIGHT,s)+(crouched?.145f*s:-.032f*gait*s)
            +(.026f+.023f*gait)*s*Mth.sin(t*.73f-s*2);
        float z=sample(LENGTH,s)*(crouched?.93f:1);
        float rad=Math.max(.01f,sample(WIDTH,s)), yRad=rad*.80f;
        // Break the color boundary along the fur instead of inserting a hard joint.
        float tip=Mth.clamp((s-(.71f+.035f*c+.023f*n))/.16f,0,1);
        int color=mix(n>.3f?SHADOW:COPPER,CREAM,tip);
        vertex(v,ps,light,color,cx+rad*c,cy+yRad*n,z,c,n,.04f);
    }
    private static int mix(int a,int b,float f){
        return (Math.round(Mth.lerp(f,a>>16&255,b>>16&255))<<16)
            |(Math.round(Mth.lerp(f,a>>8&255,b>>8&255))<<8)|Math.round(Mth.lerp(f,a&255,b&255));
    }
    private static void vertex(VertexConsumer v,PoseStack ps,int light,int color,float x,float y,float z,float nx,float ny,float nz){
        var pose=ps.last();v.addVertex(pose,x,y,z).setColor(color>>16&255,color>>8&255,color&255,255)
            .setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,nx,ny,nz);
    }
}
