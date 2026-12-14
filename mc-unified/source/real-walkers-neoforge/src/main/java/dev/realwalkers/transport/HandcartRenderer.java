package dev.realwalkers.transport;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.realwalkers.Walkers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Models the actual server entity; appearance uses the client's own vanilla block atlas. */
@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class HandcartRenderer extends EntityRenderer<Handcart> {
    private static final BlockState WOOD=Blocks.SPRUCE_PLANKS.defaultBlockState();
    private static final BlockState FRAME=Blocks.DARK_OAK_PLANKS.defaultBlockState();
    private static final BlockState IRON=Blocks.IRON_BLOCK.defaultBlockState();
    HandcartRenderer(EntityRendererProvider.Context c){super(c);shadowRadius=.50F;}

    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e){
        e.registerEntityRenderer(Walkers.HANDCART.get(),HandcartRenderer::new);
    }

    @Override public ResourceLocation getTextureLocation(Handcart e){return InventoryMenu.BLOCK_ATLAS;}

    @Override public void render(Handcart entity,float yaw,float partial,PoseStack ps,MultiBufferSource buf,int light) {
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial,entity.yRotO,entity.getYRot())));
        cube(ps,buf,light,FRAME,-.34,.27,-.53,.68,.12,.91);
        cube(ps,buf,light,WOOD,-.34,.39,-.53,.08,.34,.91);
        cube(ps,buf,light,WOOD,.26,.39,-.53,.08,.34,.91);
        cube(ps,buf,light,WOOD,-.26,.39,-.53,.52,.34,.08);
        cube(ps,buf,light,WOOD,-.26,.39,.30,.52,.34,.08);
        cube(ps,buf,light,FRAME,-.48,.205,-.22,.96,.09,.09);
        for(double x:new double[]{-.37,.27}) {
            cube(ps,buf,light,FRAME,x,.40,.32,.10,.083,.80);
            ps.pushPose();ps.translate(x+.01,.234,-.17);
            for(int i=0;i<8;i++) {
                ps.pushPose();ps.mulPose(Axis.XP.rotationDegrees(i*45));
                cube(ps,buf,light,FRAME,0,-.040,.181,.085,.080,.064);
                ps.popPose();
            }
            for(int i=0;i<4;i++) {
                ps.pushPose();ps.mulPose(Axis.XP.rotationDegrees(i*45));
                cube(ps,buf,light,WOOD,.013,-.038,-.182,.058,.076,.364);
                ps.popPose();
            }
            cube(ps,buf,light,IRON,-.004,-.052,-.052,.094,.104,.104);
            ps.popPose();
        }
        ps.popPose();
        super.render(entity,yaw,partial,ps,buf,light);
    }

    private static void cube(PoseStack s,MultiBufferSource b,int l,BlockState state,double x,double y,double z,double w,double h,double d){
        s.pushPose();s.translate(x,y,z);s.scale((float)w,(float)h,(float)d);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state,s,b,l,OverlayTexture.NO_OVERLAY);
        s.popPose();
    }
}
