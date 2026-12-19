package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

/** Authored silhouette attachments, kept separate from skins and divine effects. */
final class LineageLayer<E extends LivingEntity,M extends HumanoidModel<E>> extends RenderLayer<E,M> {
    private static final RenderType MAT=RenderType.entityTranslucent(
        ResourceLocation.fromNamespaceAndPath("realwalkers","textures/entity/lineage/pigment.png"));
    private static final ModelPart PARTS=parts();
    LineageLayer(RenderLayerParent<E,M> parent){super(parent);}
    private static void box(PartDefinition p,String n,float x,float y,float z,float a,float b,float c){
        p.addOrReplaceChild(n,CubeListBuilder.create().texOffs(0,0).addBox(x,y,z,a,b,c),PartPose.ZERO);
    }
    private static ModelPart parts(){
        var mesh=new MeshDefinition();var root=mesh.getRoot();
        box(root,"ear",-1,-3,-.75f,2,3,1.5f);box(root,"inner",-.62f,-2.15f,-.81f,1.24f,1.7f,.25f);
        box(root,"rabbit",-1,-5.9f,-.72f,2,5.9f,1.44f);box(root,"ri",-.62f,-5,-.78f,1.24f,4.6f,.27f);
        box(root,"eartip",-.61f,-3.9f,-.50f,1.22f,1.35f,1);box(root,"fang",-.32f,0,-.3f,.64f,1.2f,.65f);
        box(root,"tusk",-.45f,-1.8f,-.4f,.9f,2,1.1f);box(root,"muzzle",-2.1f,-2,-2,4.2f,2.2f,2.5f);
        box(root,"tail",-.93f,0,-.92f,1.86f,3.3f,1.84f);box(root,"tip",-1.31f,0,-1,2.62f,2.9f,2);
        box(root,"roundtail",-1.2f,-1.2f,-1.1f,2.4f,2.4f,2.2f);
        box(root,"wing",0,-.75f,-.27f,5.8f,2,.54f);box(root,"vein",0,0,-.35f,5.7f,.25f,.68f);
        box(root,"branch",-.65f,-4.6f,-.55f,1.3f,4.6f,1.1f);box(root,"leaf",-.75f,-.45f,-.18f,2.7f,.9f,.36f);
        box(root,"rim",-1.9f,-1.9f,-.9f,3.8f,3.8f,.9f);box(root,"heart",-1.1f,-1.1f,-1.3f,2.2f,2.2f,.55f);
        box(root,"strap",-.45f,-.9f,-.45f,.9f,1.8f,.9f);
        return LayerDefinition.create(mesh,32,32).bakeRoot();
    }
    private static void draw(PoseStack ps,VertexConsumer v,int light,int tone,String name){
        PARTS.getChild(name).render(ps,v,light,OverlayTexture.NO_OVERLAY,tone);
    }
    private static void at(PoseStack ps,ModelPart p,float x,float y,float z){
        ps.pushPose();p.translateAndRotate(ps);ps.translate(x/16f,y/16f,z/16f);
    }
    private static int solid(int color){return 0xff000000|color;}
    private static void wings(PoseStack ps,VertexConsumer v,int light,HumanoidModel<?> model,float age,boolean elf){
        for(int dir:new int[]{-1,1})for(int pair=0;pair<2;pair++){
            at(ps,model.body,dir*.5f,3+2*pair,2.5f);
            ps.mulPose(Axis.YP.rotationDegrees(dir*(24+(elf?4:17)*Mth.sin(age*(elf?.16f:.55f)))));
            if(dir<0)ps.mulPose(Axis.YP.rotationDegrees(180));
            ps.mulPose(Axis.ZP.rotationDegrees((pair==0?-27:18)*dir));
            if(elf)ps.scale(1.34f,.72f,1);
            if(pair>0)ps.scale(.79f,.82f,.85f);
            draw(ps,v,light,elf?0x9dadb5ef:0xa88de2dc,"wing");
            draw(ps,v,light,elf?0xe4d7dcff:0xe2defef6,"vein");ps.popPose();
        }
    }
    @Override public void render(PoseStack ps,MultiBufferSource src,int light,E actor,float phase,float power,float partial,
                                 float age,float headYaw,float pitch){
        var lineage=LineageClient.read(actor);
        if(lineage==CharacterLineage.UNSET||lineage==CharacterLineage.OUTWORLDER||actor.isInvisible())return;
        var model=getParentModel();var v=src.getBuffer(MAT);
        switch(lineage){
            case CATFOLK,BEASTFOLK,WEREWOLF,RABBITFOLK,ELF,GOBLIN,GNOME -> {
                int tint=switch(lineage){
                    case WEREWOLF->0x615c6c;case RABBITFOLK->0xe6d8cf;case ELF->0xcda887;
                    case GOBLIN->0x8c9856;case GNOME->0xda9a84;case BEASTFOLK->0xbe9472;default->0xcb996f;
                };
                boolean side=lineage==CharacterLineage.ELF||lineage==CharacterLineage.GOBLIN||lineage==CharacterLineage.GNOME;
                boolean rabbit=lineage==CharacterLineage.RABBITFOLK;
                for(int dir:new int[]{-1,1}){
                    at(ps,model.head,dir*(side?4:2.7f),side?-4:-7.6f,side?.3f:.35f);
                    ps.mulPose(Axis.ZP.rotationDegrees(dir*(side?55:rabbit?12:20)));
                    draw(ps,v,light,solid(tint),rabbit?"rabbit":"ear");
                    draw(ps,v,light,solid(side?0x9b6859:0xe3a099),rabbit?"ri":"inner");
                    if(!rabbit&&lineage!=CharacterLineage.GNOME)draw(ps,v,light,solid(tint),"eartip");
                    ps.popPose();
                }
                if(lineage==CharacterLineage.ELF)wings(ps,v,light,model,age,true);
                if(!side){
                    at(ps,model.body,0,9,2.2f);
                    ps.mulPose(Axis.XP.rotationDegrees(38));
                    ps.mulPose(Axis.ZP.rotationDegrees(Mth.sin(age*.19f)*12));
                    if(rabbit)draw(ps,v,light,solid(tint),"roundtail");
                    else{
                        draw(ps,v,light,solid(tint),"tail");
                        ps.translate(0,3.15f/16,0);ps.mulPose(Axis.XP.rotationDegrees(33));
                        draw(ps,v,light,solid(lineage==CharacterLineage.WEREWOLF?0x433e4d:0xe1bc93),
                            lineage==CharacterLineage.CATFOLK?"tail":"tip");
                    }
                    ps.popPose();
                }
                if(lineage==CharacterLineage.WEREWOLF){
                    at(ps,model.head,0,-1.3f,-4);draw(ps,v,light,solid(0x806d6b),"muzzle");ps.popPose();
                }
            }
            case VAMPIRE,ORC -> {
                for(int dir:new int[]{-1,1}){
                    at(ps,model.head,dir*(lineage==CharacterLineage.ORC?2:1.1f),lineage==CharacterLineage.ORC?-.45f:-1.55f,-4.05f);
                    draw(ps,v,light,solid(0xfff2dc),lineage==CharacterLineage.ORC?"tusk":"fang");ps.popPose();
                }
            }
            case FAIRY -> wings(ps,v,light,model,age,false);
            case TREEFOLK -> {
                for(int dir:new int[]{-1,1}){
                    at(ps,model.head,dir*2.6f,-7.5f,.5f);ps.mulPose(Axis.ZP.rotationDegrees(dir*19));
                    draw(ps,v,light,solid(0x795c3f),"branch");ps.translate(0,-3.5f/16,0);
                    draw(ps,v,light,solid(0x78a362),"leaf");ps.popPose();
                }
            }
            case DWARF -> {
                for(int dir:new int[]{-1,1}){
                    at(ps,model.head,dir*1.55f,-.3f,-4.05f);
                    draw(ps,v,light,solid(0x917171),"strap");ps.popPose();
                }
            }
            case MECHANICAL -> {
                at(ps,model.body,0,5,-2.6f);draw(ps,v,light,solid(0x706b58),"rim");
                draw(ps,v,0xf000f0,solid(0x79e0c3),"heart");ps.popPose();
            }
            default -> {}
        }
    }
}
