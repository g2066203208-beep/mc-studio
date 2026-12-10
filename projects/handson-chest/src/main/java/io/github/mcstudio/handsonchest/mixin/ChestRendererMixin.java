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
    @Unique private BlockEntity mcstudio$pushedTea;
    @Unique private net.minecraft.client.model.geom.ModelPart mcstudio$hiddenTeaRoot;
    @Unique private boolean mcstudio$oldTeaVisibility;
    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private void mcstudio$renderPressingTub(BlockEntity entity,float partialTick,PoseStack pose,MultiBufferSource buffers,CallbackInfo ci){
        if(entity.getLevel()==null||!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).toString().equals("kaleidoscope_tavern:pressing_tub"))return;
        if(io.github.mcstudio.handsonchest.client.PressingTubMotion.supported(entity)
            &&DiegesisClient.station(entity.getBlockPos()).filter(v->v.type().id().getPath().equals("tavern_pressing_tub")).isPresent())ci.cancel();
    }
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
    @Inject(method="render",at=@At("HEAD"))
    private void mcstudio$pourTea(BlockEntity entity,float partialTick,PoseStack pose,MultiBufferSource buffers,CallbackInfo ci){
        if(entity.getLevel()==null||!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).toString().equals("kaleidoscope_cookery:teapot"))return;
        var v=DiegesisClient.station(entity.getBlockPos()).filter(w->w.type().id().getPath().equals("cookery_teapot")&&w.isInUse()).orElse(null);
        if(v==null)return;
        var lid=io.github.mcstudio.handsonchest.client.TeapotLidPose.sample(v);
        if(lid.phase()>.001F){
            // Keep upstream base/chain and suppress only the sealed body. The
            // hollow replacement and moving lid are rendered by the scene.
            var renderer=((BlockEntityRenderDispatcher)(Object)this).getRenderer(entity);
            try{
                if(renderer!=null){
                    var f=renderer.getClass().getDeclaredField("model");
                    if(f.trySetAccessible()&&f.get(renderer) instanceof net.minecraft.client.model.HierarchicalModel<?> model){
                        mcstudio$hiddenTeaRoot=model.root();
                        mcstudio$oldTeaVisibility=mcstudio$hiddenTeaRoot.visible;
                        mcstudio$hiddenTeaRoot.visible=false;
                    }
                }
            }catch(ReflectiveOperationException ignored){}
            return;
        }
        var sample=io.github.mcstudio.handsonchest.client.TeapotTransferPose.sample(v);
        if(sample.kind()!=2||sample.phase()>=1)return;
        // Only move the free-standing pot; never lift an attached chain or stand.
        var state=entity.getBlockState();
        for(var property:state.getProperties())if(property instanceof net.minecraft.world.level.block.state.properties.IntegerProperty i&&i.getName().equals("variant")&&state.getValue(i)!=0)return;
        var facing=state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        var spout=facing.getClockWise();
        pose.pushPose();mcstudio$pushedTea=entity;
        pose.translate(.5,.65F*sample.arc(),.5);
        pose.mulPose(new Quaternionf().rotationAxis(-.86F*sample.arc(),-spout.getStepZ(),0,spout.getStepX()));
        pose.translate(-.5,0,-.5);
    }

    @Inject(method="render",at=@At("RETURN"))
    private void mcstudio$restoreWok(BlockEntity entity,float partialTick,PoseStack pose,MultiBufferSource buffers,CallbackInfo ci){
        if(mcstudio$pushedPan==entity){pose.popPose();mcstudio$pushedPan=null;}
        if(mcstudio$pushedTea==entity){pose.popPose();mcstudio$pushedTea=null;}
        if(mcstudio$hiddenTeaRoot!=null){mcstudio$hiddenTeaRoot.visible=mcstudio$oldTeaVisibility;mcstudio$hiddenTeaRoot=null;}
    }

    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private void mcstudio$renderBarrel(BlockEntity entity,float partialTick,PoseStack pose,MultiBufferSource buffers,CallbackInfo ci){
        if(entity.getLevel()==null||!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).toString().equals("kaleidoscope_tavern:barrel"))return;
        var view=DiegesisClient.station(entity.getBlockPos().above(2)).filter(v->v.type().id().getPath().equals("tavern_barrel")&&v.isInUse()).orElse(null);
        if(view==null)return;
        var renderer=((BlockEntityRenderDispatcher)(Object)this).getRenderer(entity);
        if(renderer==null)return;
        try{
            var modelField=renderer.getClass().getDeclaredField("model");
            if(!modelField.trySetAccessible())return;
            Object model=modelField.get(renderer);
            var rootField=model.getClass().getDeclaredField("root");
            if(!rootField.trySetAccessible())return;
            var root=(net.minecraft.client.model.geom.ModelPart)rootField.get(model);
            var close=root.getChild("close");
            var open=root.getChild("open");
            var renderFluid=renderer.getClass().getDeclaredMethod("renderFluid",entity.getClass(),PoseStack.class,MultiBufferSource.class,int.class);
            var renderItems=renderer.getClass().getDeclaredMethod("renderItems",entity.getClass(),PoseStack.class,MultiBufferSource.class,int.class,int.class,float.class);
            if(!renderFluid.trySetAccessible()||!renderItems.trySetAccessible())return;
            float angle=io.github.mcstudio.handsonchest.client.BarrelLidPose.angle(view);
            float a=angle*net.minecraft.util.Mth.DEG_TO_RAD;
            float cos=(float)Math.cos(a),sin=(float)Math.sin(a);
            var old=close.storePose();boolean cv=close.visible,ov=open.visible;
            close.visible=true;open.visible=false;
            // Native closed lid is 16x2x16; rotate about its real north edge
            // at local y=-32,z=1. Transform compensation preserves the hinge.
            close.xRot=a;close.y=-32-(-32*cos-1*sin);close.z=1-(-32*sin+cos);
            int light=LevelRenderer.getLightColor(entity.getLevel(),entity.getBlockPos());
            pose.pushPose();
            try{
                pose.translate(.5,1.5,.5);
                pose.mulPose(com.mojang.math.Axis.ZN.rotationDegrees(180));
                var facing=entity.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
                pose.mulPose(com.mojang.math.Axis.YN.rotationDegrees(180-facing.get2DDataValue()*90));
                root.render(pose,buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("kaleidoscope_tavern","textures/entity/brew/barrel.png"))),light,OverlayTexture.NO_OVERLAY);
            }finally{pose.popPose();close.loadPose(old);close.visible=cv;open.visible=ov;}
            ci.cancel();
            if(angle>30){
                renderFluid.invoke(renderer,entity,pose,buffers,light);
                renderItems.invoke(renderer,entity,pose,buffers,light,OverlayTexture.NO_OVERLAY,partialTick);
            }
        }catch(ReflectiveOperationException|IllegalArgumentException e){/* Fall back to the native renderer on optional version mismatch. */}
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
    private void mcstudio$stockpotWater(BlockEntity entity,float partialTick,PoseStack pose,MultiBufferSource buffers,CallbackInfo ci){
        if(entity.getLevel()==null||!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).toString().equals("kaleidoscope_cookery:stockpot"))return;
        var view=DiegesisClient.station(entity.getBlockPos()).filter(v->v.type().id().getPath().equals("cookery_stockpot")&&v.isBlockHidden()).orElse(null);
        if(view==null)return;
        try{
            if(entity.getClass().getMethod("getSoupBaseId").invoke(entity).toString().equals("minecraft:water")
                && ((Number)entity.getClass().getMethod("getStatus").invoke(entity)).intValue()>0
                && net.neoforged.fml.ModList.get().isLoaded("handson_delight"))ci.cancel();
        }catch(ReflectiveOperationException ignored){}
    }
    @Inject(method="render",at=@At("HEAD"),cancellable=true)
    private void mcstudio$hideChest(BlockEntity entity, float partialTick, PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
        if (entity instanceof ChestBlockEntity && DiegesisClient.station(ChestStation.anchor(entity.getLevel(),entity.getBlockPos(),entity.getBlockState()))
                .filter(view -> ChestStation.ours(view.type().id()) && view.isBlockHidden()).isPresent()) ci.cancel();
    }
}
