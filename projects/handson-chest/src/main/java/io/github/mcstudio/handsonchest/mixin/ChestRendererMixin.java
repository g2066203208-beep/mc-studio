package io.github.mcstudio.handsonchest.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pockyl.diegesis.api.client.DiegesisClient;
import io.github.mcstudio.handsonchest.ChestStation;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import io.github.mcstudio.handsonchest.CookeryWok;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.joml.Quaternionf;
import java.util.WeakHashMap;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntityRenderDispatcher.class)
abstract class ChestRendererMixin {
    @Unique private final WeakHashMap<BlockEntity,double[]> mcstudio$panMotion=new WeakHashMap<>();
    @Unique private BlockEntity mcstudio$pushedPan;
    @Inject(method="render",at=@At("HEAD"))
    private void mcstudio$renderWok(BlockEntity entity,float partialTick,PoseStack pose,MultiBufferSource buffers,CallbackInfo ci){
        if(entity.getLevel()==null||!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).toString().equals("kaleidoscope_cookery:pot"))return;
        var view=DiegesisClient.station(entity.getBlockPos()).filter(v->v.type().id().equals(CookeryWok.ID)&&v.isBlockHidden()).orElse(null);
        if(view==null){mcstudio$panMotion.remove(entity);return;}
        double now=System.nanoTime()*1e-9;
        float serial=view.state().getControl("toss_serial");
        double[] motion=mcstudio$panMotion.computeIfAbsent(entity,e->new double[]{serial,now-2,-1});
        if(motion[0]!=serial){motion[0]=serial;motion[1]=now;motion[2]=-1;}
        float t=(float)Math.max(0,Math.min(1,(now-motion[1])/.85));
        float arc=(float)Math.sin(Math.PI*t);
        float lift=.31F*arc;
        float tilt=(float)Math.sin(2*Math.PI*t)*.36F;
        var state=entity.getBlockState();
        var direction=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        pose.pushPose();
        mcstudio$pushedPan=entity;
        pose.translate(.5+direction.getStepX()*.13F*arc,lift,.5+direction.getStepZ()*.13F*arc);
        pose.mulPose(new Quaternionf().rotationAxis(tilt,-direction.getStepZ(),0,direction.getStepX()));
        pose.translate(-.5,0,-.5);
        // Render only the actual state-dependent pan (including native oil).
        // The independent static scene node renders its support if required.
        for(var property:state.getProperties())if(property instanceof BooleanProperty b&&b.getName().equals("has_base")){state=state.setValue(b,false);break;}
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state,pose,buffers,
            LevelRenderer.getLightColor(entity.getLevel(),entity.getBlockPos()),OverlayTexture.NO_OVERLAY);
        // Upstream BER draws the original ingredient stacks in this same pose.
        if(t<1&&"1".equals(System.getenv("MCSTUDIO_UI_TEST"))){
            int band=(int)(t*8);
            if(motion[2]!=band){motion[2]=band;org.slf4j.LoggerFactory.getLogger("MCStudio/HandsOnAudit").info("MCSTUDIO_WOK_RENDER {} {} {}",(int)serial,lift,tilt);}
        }
    }
    @Inject(method="render",at=@At("RETURN"))
    private void mcstudio$restoreWok(BlockEntity entity,float partialTick,PoseStack pose,MultiBufferSource buffers,CallbackInfo ci){
        if(mcstudio$pushedPan==entity){pose.popPose();mcstudio$pushedPan=null;}
    }

    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private void mcstudio$renderShaker(BlockEntity entity,float partialTick,PoseStack pose,MultiBufferSource buffers,CallbackInfo ci){
        if(entity.getLevel()==null||!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).toString().equals("kaleidoscope_tavern:shaker"))return;
        var view=DiegesisClient.station(entity.getBlockPos()).filter(v->v.type().id().getPath().equals("tavern_shaker")&&v.isInUse()).orElse(null);
        if(view==null)return;
        // Reuse the installed mod's actual baked entity model and texture.
        var renderer=((BlockEntityRenderDispatcher)(Object)this).getRenderer(entity);
        if(renderer==null)return;
        try{
            var field=renderer.getClass().getDeclaredField("model");
            if(!field.trySetAccessible())return;
            Object model=field.get(renderer);
            if(!(model.getClass().getMethod("root").invoke(model) instanceof net.minecraft.client.model.geom.ModelPart root))return;
            root.getAllParts().forEach(net.minecraft.client.model.geom.ModelPart::resetPose);
            var lid=root.getChild("bone2");
            var offset=io.github.mcstudio.handsonchest.client.ShakerLidPose.sample(view);
            // Upstream renderer's X is world +X, its Y points down. The native lid is a child of root.
            lid.x+=offset.x();lid.y-=offset.y();
            boolean previousSkip=root.skipDraw;
            root.skipDraw=Math.abs(offset.x())>.05F||Math.abs(offset.y())>.05F;
            pose.pushPose();
            try{
                pose.translate(.5,1.5,.5);
                pose.mulPose(com.mojang.math.Axis.ZN.rotationDegrees(180));
                pose.mulPose(com.mojang.math.Axis.YN.rotationDegrees(180));
                root.render(pose,buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("kaleidoscope_tavern","textures/block/mixology/shaker.png"))),
                    LevelRenderer.getLightColor(entity.getLevel(),entity.getBlockPos()),OverlayTexture.NO_OVERLAY);
            }finally{pose.popPose();root.skipDraw=previousSkip;root.getAllParts().forEach(net.minecraft.client.model.geom.ModelPart::resetPose);}
            ci.cancel();
        }catch(ReflectiveOperationException|IllegalArgumentException ignored){/* Optional mod version mismatch: native renderer stays intact. */}
    }

    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private void mcstudio$hideChest(BlockEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
        if (entity instanceof ChestBlockEntity && DiegesisClient.station(ChestStation.anchor(entity.getLevel(),entity.getBlockPos(),entity.getBlockState()))
                .filter(view -> ChestStation.ours(view.type().id()) && view.isBlockHidden()).isPresent()) ci.cancel();
    }
}
