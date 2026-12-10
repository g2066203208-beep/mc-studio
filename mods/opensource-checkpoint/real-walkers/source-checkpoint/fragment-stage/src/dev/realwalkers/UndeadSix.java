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
    private static Spectral wide,slim,fragmentWide,fragmentSlim,nightmareWide,nightmareSlim,reaperWide,reaperSlim;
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
            nightmareWide=new Spectral(context,false,false,true);nightmareSlim=new Spectral(context,true,false,true);
            reaperWide=new Spectral(context,false,false,false,true);reaperSlim=new Spectral(context,true,false,false,true);
        }
        boolean useSlim=UndeadLook.slim(w.getUUID());
        var r=stage==3?(useSlim?fragmentSlim:fragmentWide):stage==4?(useSlim?nightmareSlim:nightmareWide):stage==6?(useSlim?reaperSlim:reaperWide):(useSlim?slim:wide);
        pose.pushPose();
        if(stage==3||stage==5||stage==6)pose.translate(0,(stage==3?.27:stage==6?.24:.17)+Math.sin((w.tickCount+partial)*.11+w.getId())*.034,0);
        r.render(w,yaw,partial,pose,bs,light);pose.popPose();return true;
    }
    private static final class Spectral extends MobRenderer<Walker,PlayerModel<Walker>> {
        private final boolean slim;
        Spectral(EntityRendererProvider.Context context, boolean slim,boolean broken){
            this(context,slim,broken,false);
        }
        Spectral(EntityRendererProvider.Context context, boolean slim,boolean broken,boolean nightmare){
            this(context,slim,broken,nightmare,false);
        }
        Spectral(EntityRendererProvider.Context context,boolean slim,boolean broken,boolean nightmare,boolean reaper){
            super(context,reaper?new ReaperBody(context.bakeLayer(slim?ModelLayers.PLAYER_SLIM:ModelLayers.PLAYER),slim):nightmare?new NightmareModel<Walker>(context.bakeLayer(slim?ModelLayers.PLAYER_SLIM:ModelLayers.PLAYER),slim):renderModel(context,slim,broken),.25f);
            this.slim=slim;
            addLayer(new ItemInHandLayer<>(this,context.getItemInHandRenderer()));
            addLayer(new RenderLayer<Walker,PlayerModel<Walker>>(this){
                @Override public void render(PoseStack p,MultiBufferSource b,int light,Walker w,float s,float a,float pt,float age,float y,float pitch){
                    var m=getParentModel();
                    if(w.isInvisible())return;
                    if(m instanceof NightmareModel<?> nightmareModel)nightmareModel.shadows(p,b,light);
                    if(w.undeadStage()==5)FerrymanLayer.render(p,b,m,w,light,age);
                    if(w.undeadStage()==6)ReaperFog.render(p,b,m,w,light,age);
                }
            });
        }
        @Override public void render(Walker walker,float yaw,float tick,PoseStack p,MultiBufferSource b,int light){
            if (!(getModel() instanceof NightmareModel<?> nightmare)) {
                super.render(walker,yaw,tick,p,b,light);
                return;
            }
            nightmare.beginWalker(walker);
            try {
                super.render(walker,yaw,tick,p,b,light);
            } finally {
                nightmare.endWalker();
            }
        }
        @Override protected RenderType getRenderType(Walker w,boolean visible,boolean translucent,boolean outline){
            if(visible&&(w.undeadStage()==3||w.undeadStage()==4||w.undeadStage()==5))return RenderType.entityTranslucentCull(getTextureLocation(w));
            if(visible&&(w.undeadStage()==4||w.undeadStage()==6))return RenderType.entityTranslucent(getTextureLocation(w));
            return super.getRenderType(w,visible,translucent,outline);
        }
        @Override public ResourceLocation getTextureLocation(Walker w){
            if(w.undeadStage()>=3&&w.undeadStage()<=6)return slim?ALEX:STEVE;
            return tex("recovery_"+w.undeadStage()+(slim?"_slim":"_wide"));
        }
    }
    private static final class ReaperBody extends PlayerModel<Walker> {
        ReaperBody(net.minecraft.client.model.geom.ModelPart root,boolean slim){super(root,slim);}
        @Override public void renderToBuffer(PoseStack p,VertexConsumer v,int light,int overlay,int color){
           super.renderToBuffer(p,v,light,overlay,0x824B4A60);
        }
    }
    private static PlayerModel<Walker> renderModel(EntityRendererProvider.Context context,boolean slim,boolean broken){
        var root=context.bakeLayer(slim?ModelLayers.PLAYER_SLIM:ModelLayers.PLAYER);
        return broken ? new IntactGhostModel(root,slim) : new PlayerModel<>(root,slim);
    }
}
