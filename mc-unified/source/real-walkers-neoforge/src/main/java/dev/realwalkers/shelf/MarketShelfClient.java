package dev.realwalkers.shelf;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.LightTexture;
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
  static final ResourceLocation PRICE_COIN=ResourceLocation.fromNamespaceAndPath("realwalkers","angel_coin_1");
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
    if(!sold){pose.pushPose();pose.scale(.32f,.32f,.32f);renderer.renderStatic(shelf.stock[index],ItemDisplayContext.FIXED,light,overlay,pose,buffers,shelf.getLevel(),index);pose.popPose();}
    else{
     var spr=renderer.getModel(offer,shelf.getLevel(),null,index).getParticleIcon();
     var v=buffers.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));var p=pose.last();
     quad(v,p,-.098f,-.098f,spr.getU0(),spr.getV1(),light,overlay);
     quad(v,p,.098f,-.098f,spr.getU1(),spr.getV1(),light,overlay);
     quad(v,p,.098f,.098f,spr.getU1(),spr.getV0(),light,overlay);
     quad(v,p,-.098f,.098f,spr.getU0(),spr.getV0(),light,overlay);
    }
    // Keep the price associated with this slot but ahead of the stocked mesh and under the shelf board.
    // Thick 3D foods and the new deeper side profile would otherwise obscure it from a normal viewing height.
    pose.translate(0,.103,.243);
    var coin=BuiltInRegistries.ITEM.getOptional(PRICE_COIN).orElse(null);
    final int labelLight=LightTexture.pack(14,10);
    if(coin!=null){
      pose.pushPose();pose.translate(-.042,0,0);
      pose.scale(.086f,.086f,.086f);
      renderer.renderStatic(new ItemStack(coin),ItemDisplayContext.FIXED,labelLight,overlay,pose,buffers,shelf.getLevel(),index);
      pose.popPose();
    }
    pose.translate(.031,0,0);pose.scale(.006f,-.006f,.006f);
    String price=Integer.toString(shelf.price[index]);
    font.drawInBatch(price,0,-4,sold?0xffb9a777:0xffffdf84,true,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,labelLight);
    pose.popPose();
   }
   pose.popPose();
  }
  static void quad(VertexConsumer v,PoseStack.Pose p,float x,float y,float u,float w,int light,int overlay){
   v.addVertex(p.pose(),x,y,0).setColor(255,255,255,115).setUv(u,w).setOverlay(overlay).setLight(light).setNormal(p,0,0,1);
  }
 }
}
