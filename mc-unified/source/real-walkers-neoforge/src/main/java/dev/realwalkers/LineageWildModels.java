package dev.realwalkers;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Original native-rig silhouettes. No faction, equipment, or player-skin replacement. */
final class LineageWildModels {
    private static final RenderType MAT=RenderType.entityTranslucent(
        ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/lineage/pigment.png"));
    private static final ModelPart KIT=parts();
    private static void box(PartDefinition p,String n,float x,float y,float z,float a,float b,float c){
        p.addOrReplaceChild(n,CubeListBuilder.create().texOffs(0,0).addBox(x,y,z,a,b,c),PartPose.ZERO);
    }
    private static ModelPart parts(){
        var m=new MeshDefinition();var p=m.getRoot();
        box(p,"ear",-1.2f,-3.2f,-.65f,2.4f,3.2f,1.3f);
        box(p,"point",-.72f,-4,-.44f,1.44f,1.5f,.88f);
        box(p,"earInner",-.70f,-2.85f,-.72f,1.4f,1.9f,.22f);
        box(p,"disk",-1.55f,-2.4f,-.65f,3.1f,3.1f,1.3f);
        box(p,"diskInner",-1.02f,-1.9f,-.73f,2.04f,2.06f,.25f);
        box(p,"horn",-.47f,-3.15f,-.55f,.94f,3.15f,1.1f);
        box(p,"fork",-.3f,-2.55f,-.34f,.6f,2.55f,.68f);
        box(p,"nose",-1.25f,-.62f,-1.5f,2.5f,1.24f,1.65f);
        box(p,"beak",-.7f,-.2f,-1.65f,1.4f,1.15f,1.65f);
        box(p,"whisker",0,-.14f,-.18f,2.2f,.28f,.36f);
        box(p,"goatee",-.66f,0,-.55f,1.32f,2.3f,1.1f);
        box(p,"plume",-1.32f,0,-1.18f,2.64f,4,2.36f);
        box(p,"plumeTip",-.94f,0,-.88f,1.88f,2.9f,1.76f);
        box(p,"tail",-.55f,0,-.52f,1.1f,4.8f,1.04f);
        box(p,"taper",-.32f,0,-.32f,.64f,3.7f,.64f);
        box(p,"tuft",-.7f,-2.6f,-.42f,1.4f,2.6f,.84f);
        box(p,"feather",-.55f,0,-.34f,1.1f,3.2f,.68f);
        box(p,"eyepod",-1.34f,-1.4f,-1.2f,2.68f,1.7f,2.4f);
        box(p,"eye",-.70f,-.98f,-1.31f,1.4f,.9f,.35f);
        box(p,"mushroomRim",-5.5f,-.3f,-5.5f,11,1.15f,11);
        box(p,"mushroomCap",-4.9f,-1.6f,-4.9f,9.8f,1.55f,9.8f);
        box(p,"mushroomPeak",-3.9f,-2.6f,-3.9f,7.8f,1.25f,7.8f);
        box(p,"fleck",-.54f,-.44f,-.5f,1.08f,.49f,1);
        box(p,"stone",-.9f,-.28f,-2.2f,4.3f,3.9f,4.4f);
        box(p,"mica",-.7f,.2f,-2.24f,3.45f,.54f,.27f);
        box(p,"brow",-2.7f,-.55f,-.25f,5.4f,1.25f,.85f);
        box(p,"mothWing",0,-1.5f,-.44f,5.3f,3.2f,.88f);
        box(p,"mothEdge",.5f,.9f,-.46f,4.55f,.65f,.92f);
        box(p,"mothSpot",2.75f,-.67f,-.49f,1.25f,1.3f,.21f);
        return LayerDefinition.create(m,32,32).bakeRoot();
    }
    private static void draw(PoseStack ps,VertexConsumer v,int light,String name,int rgb){
        KIT.getChild(name).render(ps,v,light,OverlayTexture.NO_OVERLAY,0xff000000|rgb);
    }
    private static void mount(PoseStack ps,ModelPart model,float x,float y,float z){
        ps.pushPose();model.translateAndRotate(ps);ps.translate(x/16f,y/16f,z/16f);
    }
    private static void ear(PoseStack ps,VertexConsumer v,int l,ModelPart h,int d,float x,float y,float roll,int col,int inner,boolean round){
        mount(ps,h,x*d,y,-.15f);ps.mulPose(Axis.ZP.rotationDegrees(d*roll));
        draw(ps,v,l,round?"disk":"ear",col);draw(ps,v,l,round?"diskInner":"earInner",inner);
        if(!round)draw(ps,v,l,"point",col);
        ps.popPose();
    }
    private static void tail(PoseStack ps,VertexConsumer v,int light,ModelPart body,float age,int c,int tip,boolean thick,float tilt){
        mount(ps,body,0,9.9f,2.15f);ps.mulPose(Axis.XP.rotationDegrees(tilt));ps.mulPose(Axis.ZP.rotationDegrees(Mth.sin(.19f*age)*14));
        draw(ps,v,light,thick?"plume":"tail",c);ps.translate(0,(thick?3.8f:4.65f)/16,0);
        ps.mulPose(Axis.XP.rotationDegrees(26));draw(ps,v,light,thick?"plumeTip":"taper",tip);ps.popPose();
    }
    static void render(CharacterLineage k,HumanoidModel<?> m,PoseStack ps,MultiBufferSource src,int light,float age){
        var v=src.getBuffer(MAT);var h=m.head;
        switch(k){
            case FOXFOLK->{
                for(int d:new int[]{-1,1})ear(ps,v,light,h,d,2.6f,-7.85f,22,0xbb592e,0x3e2929,false);
                mount(ps,h,0,-1.45f,-3.95f);draw(ps,v,light,"nose",0x342a29);ps.popPose();
                tail(ps,v,light,m.body,age,0xbb592e,0xf0d0a1,true,62);
            }
            case DEERFOLK,GOATFOLK->{
                boolean deer=k==CharacterLineage.DEERFOLK;
                for(int d:new int[]{-1,1}){
                    ear(ps,v,light,h,d,3.82f,-4.3f,66,deer?0x936245:0xb0a08b,0xd7a695,false);
                    mount(ps,h,d*2.1f,-7.8f,.9f);ps.mulPose(Axis.ZP.rotationDegrees(d*23));
                    draw(ps,v,light,"horn",deer?0xab875b:0x717478);
                    ps.translate(0,-2.8f/16,0);ps.mulPose(Axis.ZP.rotationDegrees(d*(deer?15:-38)));
                    draw(ps,v,light,"fork",deer?0xb1976d:0x8d8f90);
                    if(deer){ps.mulPose(Axis.ZP.rotationDegrees(-70*d));draw(ps,v,light,"fork",0xb1976d);}
                    ps.popPose();
                }
                if(!deer){mount(ps,h,0,-.1f,-3.98f);draw(ps,v,light,"goatee",0x82746a);ps.popPose();}
            }
            case BEARFOLK,MOUSEFOLK,OTTERFOLK->{
                boolean bear=k==CharacterLineage.BEARFOLK,mouse=k==CharacterLineage.MOUSEFOLK;
                int col=bear?0x796052:mouse?0xb9a49c:0x8b624b;
                for(int d:new int[]{-1,1}){
                    ear(ps,v,light,h,d,mouse?3.8f:3.15f,mouse?-6.9f:-7.55f,mouse?36:22,col,mouse?0xd6939b:0xad866f,true);
                    if(!bear){
                        mount(ps,h,d*1.05f,-1.37f,-4.02f);if(d<0)ps.mulPose(Axis.YP.rotationDegrees(180));
                        draw(ps,v,light,"whisker",0xefe0cc);ps.translate(0,.38f/16,0);ps.mulPose(Axis.ZP.rotationDegrees(11*d));
                        draw(ps,v,light,"whisker",0xe0c9b3);ps.popPose();
                    }
                }
                mount(ps,h,0,-1.38f,-3.89f);if(bear)ps.scale(1.37f,1.2f,1);
                draw(ps,v,light,"nose",bear?0x514447:0x67474b);ps.popPose();
                if(!bear)tail(ps,v,light,m.body,age,mouse?0xbd9288:col,mouse?0xe0aa9a:0x967461,!mouse,mouse?36:72);
            }
            case OWLFOLK->{
                for(int d:new int[]{-1,1}){
                    mount(ps,h,d*2.7f,-7.4f,-.1f);ps.mulPose(Axis.ZP.rotationDegrees(d*19));
                    draw(ps,v,light,"tuft",0x866750);ps.popPose();
                    mount(ps,m.body,d*2.3f,5.2f,2.21f);ps.mulPose(Axis.ZP.rotationDegrees(d*14));
                    for(int j=0;j<3;j++){draw(ps,v,light,"feather",j==1?0xb18d61:0x745747);ps.translate(d*.9f/16,.6f/16,0);}
                    ps.popPose();
                }
                mount(ps,h,0,-2.45f,-3.85f);draw(ps,v,light,"beak",0xcc9951);ps.popPose();
            }
            case LIZARDFOLK->{
                for(int i=0;i<4;i++){
                    mount(ps,h,0,-7.8f,-1.2f+i*1.15f);ps.scale(1,.55f+i*.13f,.8f);
                    draw(ps,v,light,"tuft",i%2==0?0x64876a:0x4d6b56);ps.popPose();
                }
                tail(ps,v,light,m.body,age,0x668166,0x9da576,true,75);
            }
            case FROGFOLK->{
                for(int d:new int[]{-1,1}){
                    mount(ps,h,d*2.7f,-7.7f,-2.3f);
                    draw(ps,v,light,"eyepod",0x87a45f);draw(ps,v,light,"eye",0xedc567);
                    ps.translate(0,0,-.08f/16);ps.scale(.38f,.79f,1);
                    draw(ps,v,light,"eye",0x303434);ps.popPose();
                }
            }
            case MUSHROOMFOLK->{
                mount(ps,h,0,-8,0);
                draw(ps,v,light,"mushroomRim",0xb99579);draw(ps,v,light,"mushroomCap",0xa55b53);
                draw(ps,v,light,"mushroomPeak",0xb9725f);
                for(int i=0;i<5;i++){
                    ps.pushPose();ps.translate((i%2==0?-1:1)*(1+i*.5)/16,-2.61f/16,(i-2)*1.36/16);
                    draw(ps,v,light,"fleck",0xe9c696);ps.popPose();
                }
                ps.popPose();
            }
            case STONEFOLK->{
                for(var arm:List.of(m.leftArm,m.rightArm)){
                    mount(ps,arm,arm==m.leftArm?0:-2.7f,.2f,0);
                    draw(ps,v,light,"stone",0x707683);draw(ps,v,light,"mica",0x9b9d89);ps.popPose();
                }
                mount(ps,h,0,-5.75f,-4);draw(ps,v,light,"brow",0x7b7e83);ps.popPose();
            }
            case MOTHFOLK->{
                for(int d:new int[]{-1,1}){
                    mount(ps,h,d*2.18f,-7.8f,-1.25f);ps.mulPose(Axis.ZP.rotationDegrees(d*27));
                    draw(ps,v,light,"horn",0x8a7161);ps.translate(0,-2.2f/16,0);
                    draw(ps,v,light,"tuft",0xceb398);ps.popPose();
                    for(int layer=0;layer<2;layer++){
                        mount(ps,m.body,d*.5f,4.3f+2.4f*layer,2.8f);
                        ps.mulPose(Axis.YP.rotationDegrees(d*(22+4*Mth.sin(age*.15f))));
                        if(d<0)ps.mulPose(Axis.YP.rotationDegrees(180));
                        ps.mulPose(Axis.ZP.rotationDegrees(d*(layer==0?-22:20)));
                        if(layer==1)ps.scale(.79f,.83f,.9f);
                        draw(ps,v,light,"mothWing",layer==0?0xb49c83:0x887766);
                        draw(ps,v,light,"mothEdge",0x716557);draw(ps,v,light,"mothSpot",0xddc5a2);ps.popPose();
                    }
                }
            }
            default->throw new IllegalArgumentException("No wild model for "+k);
        }
    }
}
