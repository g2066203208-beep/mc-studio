package dev.realwalkers;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** True item icon rendered towards the chair, spatially anchored so it never billboards into neighbors. */
@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class SeatIconPlinthClient {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e){e.registerBlockEntityRenderer(SeatIconPlinth.TYPE,Projector::new);}
    private static final class Projector implements BlockEntityRenderer<SeatIconPlinth.Icon>{
        private final net.minecraft.client.renderer.entity.ItemRenderer items;
        Projector(BlockEntityRendererProvider.Context c){items=c.getItemRenderer();}
        @Override public void render(SeatIconPlinth.Icon icon,float tick,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
            if(icon.graphic.isEmpty())return;
            var f=icon.getBlockState().getValue(SeatIconPlinth.FACING);
            pose.pushPose();pose.translate(.5,.43,.5);
            pose.mulPose(Axis.YP.rotationDegrees(switch(f){case NORTH->180;case EAST->90;case WEST->-90;default->0;}));
            pose.scale(.34f,.34f,.34f);
            items.renderStatic(icon.graphic,ItemDisplayContext.FIXED,LightTexture.FULL_BRIGHT,overlay,pose,buffers,icon.getLevel(),0);
            pose.popPose();
        }
        @Override public int getViewDistance(){return 40;}
    }
}
