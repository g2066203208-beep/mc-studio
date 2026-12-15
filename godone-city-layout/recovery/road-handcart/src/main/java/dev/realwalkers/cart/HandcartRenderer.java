package dev.realwalkers.cart;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Compact two-wheel, two-handle Minecraft cargo carrier made from vanilla block models and atlases. */
@EventBusSubscriber(modid="aeroprobe",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class HandcartRenderer extends EntityRenderer<GodoneHandcart>{
    private final net.minecraft.client.renderer.block.BlockRenderDispatcher blocks;
    private static final ResourceLocation ATLAS=ResourceLocation.parse("minecraft:textures/atlas/blocks.png");
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e){
        if(HandcartRegistry.ENABLED)
            e.registerEntityRenderer((net.minecraft.world.entity.EntityType<GodoneHandcart>) HandcartRegistry.type(),HandcartRenderer::new);
    }
    public HandcartRenderer(EntityRendererProvider.Context c){super(c);blocks=c.getBlockRenderDispatcher();shadowRadius=.48f;}
    @Override public ResourceLocation getTextureLocation(GodoneHandcart cart){return ATLAS;}
    @Override public void render(GodoneHandcart cart,float yaw,float partial,PoseStack pose,MultiBufferSource buffer,int light){
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        var oak=Blocks.SPRUCE_PLANKS.defaultBlockState();
        var wood=Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState();
        var iron=Blocks.IRON_BLOCK.defaultBlockState();
        var dark=Blocks.DEEPSLATE_TILES.defaultBlockState();
        box(oak,pose,buffer,light,-.42,.27,-.48,.84,.12,.96);
        for(int side:new int[]{-1,1}){
            float x=side<0?-.42f:.34f;
            box(oak,pose,buffer,light,x,.39,-.47,.08,.30,.94);
            box(wood,pose,buffer,light,x,.43, .40,.075,.065,.28);
            box(wood,pose,buffer,light,x,.43,-.68,.075,.065,.28);
            float wx=side<0?-.57f:.43f;
            // 8-sided-looking silhouette from five blocks; visual wheel fits the 1.18 collision width.
            box(dark,pose,buffer,light,wx,.045,-.19,.13,.38,.38);
            box(wood,pose,buffer,light,wx-side*.006,.107,-.25,.12,.25,.50);
            box(wood,pose,buffer,light,wx-side*.006,0,-.129,.12,.48,.258);
            box(iron,pose,buffer,light,side<0?-.59:.53,.186,-.052,.06,.104,.104);
        }
        for(int side:new int[]{-1,1}){
            box(oak,pose,buffer,light,-.35,.39,side<0?-.47:.39,.7,.27,.08);
            box(wood,pose,buffer,light,-.42,.437,side<0?-.72:.665,.84,.060,.06);
        }
        pose.popPose();super.render(cart,yaw,partial,pose,buffer,light);
    }
    private void box(BlockState state,PoseStack p,MultiBufferSource b,int light,double x,double y,double z,double w,double h,double d){
        p.pushPose();p.translate(x,y,z);p.scale((float)w,(float)h,(float)d);
        blocks.renderSingleBlock(state,p,b,light,OverlayTexture.NO_OVERLAY);p.popPose();
    }
}
