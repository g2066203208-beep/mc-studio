package dev.realwalkers.shelf;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.core.Direction;
import net.minecraft.world.item.*;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class MarketShelfClient {
 @SubscribeEvent public static void init(EntityRenderersEvent.RegisterRenderers e){e.registerBlockEntityRenderer(MarketShelf.TYPE,Display::new);}
 static final class Display implements BlockEntityRenderer<MarketShelf.Shelf>{
  final Font font;
  Display(BlockEntityRendererProvider.Context ctx){font=ctx.getFont();}
  @Override public void render(MarketShelf.Shelf shelf,float tick,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
   var f=shelf.getBlockState().getValue(MarketShelf.FACING);
   float angle=switch(f){case EAST->-90;case SOUTH->180;case WEST->90;default->0;};
   pose.pushPose();pose.translate(.5,0,.5);pose.mulPose(Axis.YP.rotationDegrees(angle));
   var renderer=Minecraft.getInstance().getItemRenderer();
   for(int index=0;index<MarketShelf.SLOTS;index++){
    var offer=shelf.offer[index]; if(offer.isEmpty())continue;
    boolean back=index>=6;int s=index%6; double x=(s%3-1)*.253*(back?-1:1), y=s>=3?.717:.282; double z=back?.245:-.245;
    boolean sold=shelf.stock[index].isEmpty();
    pose.pushPose();pose.translate(x,y,z); if(!back)pose.mulPose(Axis.YP.rotationDegrees(180));
    if(!sold){pose.scale(.27f,.27f,.27f);renderer.renderStatic(shelf.stock[index],ItemDisplayContext.FIXED,light,overlay,pose,buffers,shelf.getLevel(),index);}
    else{
     var spr=renderer.getModel(offer,shelf.getLevel(),null,index).getParticleIcon();
     var v=buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));var p=pose.last();
     quad(v,p,-.098f,-.098f,spr.getU0(),spr.getV1(),light,overlay);
     quad(v,p,.098f,-.098f,spr.getU1(),spr.getV1(),light,overlay);
     quad(v,p,.098f,.098f,spr.getU1(),spr.getV0(),light,overlay);
     quad(v,p,-.098f,.098f,spr.getU0(),spr.getV0(),light,overlay);
    }
    pose.popPose();
    pose.pushPose();pose.translate(x,s>=3?.586:.151,back?.502:-.502);
    if(!back)pose.mulPose(Axis.YP.rotationDegrees(180));pose.scale(.0036f,-.0036f,.0036f);
    String name=font.plainSubstrByWidth(offer.getHoverName().getString(),56);
    word(name,-9,0xff241c16,pose,buffers,light);
    word(shelf.price[index]+" 币"+(sold?" 售罄":""),1,sold?0xff8b2315:0xff241c16,pose,buffers,light);
    pose.popPose();
   }
   pose.popPose();
  }
  void word(String s,int y,int color,PoseStack p,MultiBufferSource b,int light){
   font.drawInBatch(s,-font.width(s)/2f,y,color,false,p.last().pose(),b,Font.DisplayMode.NORMAL,0,light);
  }
  static void quad(VertexConsumer v,PoseStack.Pose p,float x,float y,float u,float w,int light,int overlay){
   v.addVertex(p.pose(),x,y,0).setColor(255,255,255,115).setUv(u,w).setOverlay(overlay).setLight(light).setNormal(p,0,0,1);
  }
 }
}
