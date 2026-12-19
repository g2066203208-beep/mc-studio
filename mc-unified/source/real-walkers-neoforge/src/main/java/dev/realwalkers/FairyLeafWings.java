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
import net.minecraft.world.entity.LivingEntity;

/** Four leaf-shaped panels drawn on a pixel grid; no intersecting translucent cuboids. */
final class FairyLeafWings {
    private static final RenderType MATERIAL=RenderType.entityCutoutNoCull(
        ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/lineage/pigment.png"));
    private static final String[] HIGH={
        ".......ll.","......lssl",".....lsssl","....lsmssl","...lsmmssl",
        "..lsmmssl.","..lmmssl..",".lmsssl...","lssssl....","lslll.....","ll........"
    };
    private static final String[] LOW={
        "ll.......","lsll.....","lsssl....",".lsmsll..","..lsmssl.",
        "...lssssl","....lslsl",".....ll.."
    };
    private static final int RIM=0x7ba995, FACE=0xc9e5cc, VEIN=0x96cbb0, TIP=0xe5f3cf;
    private record Panel(float x0,float x1,float y,int color,boolean flex) {}
    private static final Panel[] UPPER=panels(HIGH,8,6);
    private static final Panel[] LOWER=panels(LOW,2,5);

    private FairyLeafWings(){}

    private static Panel[] panels(String[] shape,int origin,int hinge){
        var rows=new java.util.ArrayList<Panel>();
        for(int j=0;j<shape.length;j++){
            String line=shape[j];
            int i=0;
            while(i<line.length()){
                char c=line.charAt(i); int start=i++; if(c=='.')continue;
                boolean flex=start>=hinge;
                while(i<line.length()&&line.charAt(i)==c&&(i>=hinge)==flex)i++;
                int color=switch(c){case 'm'->VEIN;case 's'->j<3?TIP:FACE;default->RIM;};
                rows.add(new Panel(start,i,j-origin,color,flex));
            }
        }
        return rows.toArray(Panel[]::new);
    }

    static void render(HumanoidModel<?> model,LivingEntity actor,PoseStack p,MultiBufferSource buffers,
                       int light,float age,float movement){
        var out=buffers.getBuffer(MATERIAL);
        float active=Mth.clamp(movement*2.6f,0,1);
        float tucked=actor.isCrouching()?1:0;
        float air=actor.onGround()?0:1;
        float phase=age*(air>.5f?.62f:.27f)+(actor.getId()&15)*.21f;
        for(int side:new int[]{-1,1}){
            for(int pair=0;pair<2;pair++){
                boolean high=pair==0;
                float beat=Mth.sin(phase-pair*.72f+side*.12f);
                float lag=Mth.sin(phase-.76f-pair*.72f+side*.12f);
                p.pushPose();
                model.body.translateAndRotate(p);
                p.translate(side*.92/16,(high?3.30:5.2)/16,(high?2.24:2.50)/16);
                // Spread remains visible at idle; a crouch folds the panels backwards.
                p.mulPose(Axis.YP.rotationDegrees(-side*((high?24:33)+tucked*30+beat*(8+active*7+air*15))));
                p.mulPose(Axis.ZP.rotationDegrees(side*((high?-7:12)+beat*(3+active*3))));
                if(!high)p.scale(.90f,.86f,1);
                int hinge=high?6:5;
                Panel[] panels=high?UPPER:LOWER;
                for(var r:panels)if(!r.flex)quad(p,out,light,r,side);
                p.translate(side*hinge/16f,0,0);
                p.mulPose(Axis.YP.rotationDegrees(-side*(5+lag*(6+air*8))));
                p.translate(-side*hinge/16f,0,0);
                for(var r:panels)if(r.flex)quad(p,out,light,r,side);
                p.popPose();
            }
        }
    }

    private static void quad(PoseStack p,VertexConsumer v,int light,Panel r,int side){
        var pose=p.last();float x0=side*r.x0/16f,x1=side*r.x1/16f,y0=r.y/16f,y1=(r.y+1)/16f;
        vert(pose,v,light,r.color,x0,y0);vert(pose,v,light,r.color,x0,y1);
        vert(pose,v,light,r.color,x1,y1);vert(pose,v,light,r.color,x1,y0);
    }

    private static void vert(PoseStack.Pose pose,VertexConsumer v,int light,int tint,float x,float y){
        v.addVertex(pose,x,y,0).setColor(0xff000000|tint).setUv(.5f,.5f)
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose,0,0,1);
    }
}
