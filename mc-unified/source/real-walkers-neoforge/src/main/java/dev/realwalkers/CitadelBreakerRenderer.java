package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Block-textured, articulated silhouette; no dependency on Sable physics or loose moving blocks. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class CitadelBreakerRenderer extends EntityRenderer<CitadelBreaker> {
 private final BlockRenderDispatcher blocks;
 CitadelBreakerRenderer(EntityRendererProvider.Context context){super(context);blocks=context.getBlockRenderDispatcher();shadowRadius=8;}
 @SubscribeEvent @SuppressWarnings("unchecked") public static void register(EntityRenderersEvent.RegisterRenderers event){
  BuiltInRegistries.ENTITY_TYPE.getOptional(CitadelBreaker.ID).ifPresent(t->event.registerEntityRenderer((EntityType<CitadelBreaker>)t,CitadelBreakerRenderer::new));
 }
 @Override public ResourceLocation getTextureLocation(CitadelBreaker e){return TextureAtlas.LOCATION_BLOCKS;}
 private void box(PoseStack mx,MultiBufferSource stream,int light,Block material,double x,double y,double z,float w,float h,float d){
  mx.pushPose();mx.translate(x-w/2,y,z-d/2);mx.scale(w,h,d);
  blocks.renderSingleBlock(material.defaultBlockState(),mx,stream,light,OverlayTexture.NO_OVERLAY);mx.popPose();
 }
 @Override public void render(CitadelBreaker boss,float yaw,float partial,PoseStack mx,MultiBufferSource stream,int light){
  boolean open=boss.exposed()>0;double age=boss.tickCount+partial;int warning=boss.strike();double drop=open?8.0:0;
  double sway=Math.sin(age*.035)*.22;boolean dying=boss.isDeadOrDying();
  int glow=0x00E000B0;int lit=Math.max(light,0x00600080);
  mx.pushPose();
  if(dying){float death=Math.min(1,boss.deathTime/20f);mx.translate(0,-death*2,0);mx.mulPose(Axis.XP.rotationDegrees(death*38));}
  for(int s:new int[]{-1,1}){
   double x=s*4;
   box(mx,stream,lit,Blocks.POLISHED_BLACKSTONE_BRICKS,x,.08,0,5.0f,2.0f,6.7f);
   box(mx,stream,lit,Blocks.DEEPSLATE_TILES,x,2.0,-1,3.9f,4.1f,4.4f);
   box(mx,stream,lit,Blocks.BASALT,x+s*.8,6.0,-1,3.0f,(float)((open?2.1:5.5)),3.0f);
   box(mx,stream,lit,Blocks.BLACKSTONE,s*8.0,3.5,1.0,3.8f,4.0f,4.0f);
   mx.pushPose();mx.translate(s*6.2,11-drop*.65+sway,1.5);
   float forearm=warning==0?9:warning<33?-(warning*1.5f):18;
   mx.mulPose(Axis.XP.rotationDegrees(forearm));
   box(mx,stream,lit,Blocks.POLISHED_BASALT,0,-3.9,0,3.9f,6.9f,4.3f);
   box(mx,stream,lit,Blocks.CRACKED_DEEPSLATE_BRICKS,s*.7,2.2,-1,5.2f,3.3f,5.0f);
   box(mx,stream,lit,Blocks.DEEPSLATE_TILES,0,-5.4,0,4.3f,2.4f,4.5f);
   box(mx,stream,glow,Blocks.CRYING_OBSIDIAN,s*1.4,-.8,2.16,.60f,2.5f,.22f);
   mx.popPose();
  }
  box(mx,stream,lit,Blocks.BLACKSTONE,0,10.1-drop,0,10.1f,8.2f,9.2f);
  box(mx,stream,lit,Blocks.CRACKED_DEEPSLATE_BRICKS,0,16.5-drop,1,7.2f,3.4f,7.1f);
  box(mx,stream,lit,Blocks.OBSIDIAN,0,19.5-drop,1,4.2f,3.0f,4.0f);
  box(mx,stream,glow,Blocks.SHROOMLIGHT,-1.1,21-drop,3,.7f,.34f,.18f);
  box(mx,stream,glow,Blocks.SHROOMLIGHT,1.1,21-drop,3,.7f,.34f,.18f);
  // Half a belfry is visibly lodged in its back, with open space behind the arch.
  box(mx,stream,lit,Blocks.DEEPSLATE_TILES,1.4,17.5-drop,-3.5,8.6f,1.4f,6.4f);
  for(int s:new int[]{-1,1}){
   box(mx,stream,lit,Blocks.POLISHED_BLACKSTONE_BRICKS,1.4+s*3.1,18.9-drop,-3.4,1.5f,7.0f,3.1f);
   box(mx,stream,lit,Blocks.POLISHED_BASALT,1.4+s*3.2,25.5-drop,-3.6,1.8f,1.8f,3.2f);
  }
  box(mx,stream,lit,Blocks.CRACKED_DEEPSLATE_BRICKS,1.7,25-drop,-3.7,7.5f,1.55f,4.1f);
  box(mx,stream,lit,Blocks.BLACKSTONE,2.7,26.5-drop,-3.9,4f,1.7f,3.3f);
  box(mx,stream,lit,Blocks.OBSIDIAN,3.1,28-drop,-4.3,2.7f,1.2f,2.3f);
  box(mx,stream,lit,Blocks.GILDED_BLACKSTONE,1.4,20.1-drop,-3.4,3.0f,3.8f,1.9f);
  double core=open?1.35:10.2;
  box(mx,stream,lit,Blocks.GILDED_BLACKSTONE,0,core,6,2.8f,2.4f,2.5f);
  box(mx,stream,open?glow:lit,open?Blocks.SHROOMLIGHT:Blocks.OBSIDIAN,0,core+.1,7.26,1.38f,1.8f,.29f);
  box(mx,stream,lit,Blocks.POLISHED_BLACKSTONE_BRICKS,0,core-.24,6.1,3.3f,.33f,2.8f);
  mx.popPose();super.render(boss,yaw,partial,mx,stream,light);
 }
}
