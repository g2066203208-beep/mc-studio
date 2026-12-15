package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import traben.entity_model_features.EMFAnimationApi;
import traben.entity_model_features.models.IEMFModel;

/** Compile-only against installed EMF/ETF. Registers one official callback and never edits their assets. */
final class RoadNpcEmf11 implements RoadNpcFreshPack.Backend {
    private boolean walkingProof,idleProof;
    RoadNpcEmf11() throws Exception{
        if(EMFAnimationApi.getApiVersion()!=11)throw new UnsupportedOperationException("unsupported EMF animation API");
        if(!EMFAnimationApi.registerAnimationHook(new EMFAnimationApi.EMFAnimationHook(){
            @Override public void onAnimationEnd(AnimationContext context,boolean canceled){afterAuthor(context,canceled);}
        }))throw new IllegalStateException("EMF declined hook");
    }
    @Override public ModelPart bake(EntityRendererProvider.Context context){
        // Call in the renderer constructor, just before PlayerModel consumes the baked EMF root.
        // No fake Player entity and no animator is called by this bake.
        return EMFAnimationApi.bakeLayer(ModelLayers.PLAYER,EntityType.PLAYER);
    }
    @Override public boolean animated(PlayerModel<?> model){
        if(!EMFAnimationApi.isModelAnimatedByEMF(model))return false;
        var root=((IEMFModel)model).emf$getEMFRootModel();
        return root!=null&&root.containsCustomAnims;
    }
    private void afterAuthor(EMFAnimationApi.EMFAnimationHook.AnimationContext ctx,boolean canceled){
        var scope=RoadNpcFreshPack.current();
        var root=ctx.animatingModelRoot();
        var state=ctx.activeState();
        if(scope==null||canceled||ctx.error()!=null||state==null||root==null||
            !scope.npc().getUUID().equals(state.uuid())||((IEMFModel)scope.model()).emf$getEMFRootModel()!=root)return;
        boolean moving=state.limbDistance()>.09f;
        if(RoadNpcFreshPack.PROOF&&((moving&&!walkingProof)||(!moving&&!idleProof))){
            if(moving)walkingProof=true;else idleProof=true;
            String resource=root.directoryContext==null?"":root.directoryContext.getFinalFileLocation();
            var id=ResourceLocation.tryParse(resource);
            String pack=id==null?"unknown":Minecraft.getInstance().getResourceManager().getResource(id)
                .map(r->r.sourcePackId()).orElse("unknown");
            LogUtils.getLogger().info("GODONE_NPC_EMF_AUTHORED_FRAME npc_type=godone:road_pedestrian moving={} limb_distance={} native_author_callback=true asset={} pack={} skin_passthrough={}",
                moving,state.limbDistance(),resource,pack,root.getTopLevelJemTexture()==null);
        }
    }
}
