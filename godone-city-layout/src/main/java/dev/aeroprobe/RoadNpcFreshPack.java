package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import dev.realwalkers.city.FlatRoadPedestrian;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.neoforged.fml.ModList;

/** Optional client bridge. Model/texture resources are always taken from the live resource manager. */
final class RoadNpcFreshPack {
    static final boolean PROOF=Boolean.getBoolean("godone.freshPackProof");
    private static final ThreadLocal<Pass> CURRENT=new ThreadLocal<>();
    private static final class OptionalBackend{static final Backend INSTANCE=findBackend();}
    interface Backend{
        ModelPart bake(EntityRendererProvider.Context context);
        boolean animated(PlayerModel<?> model);
    }
    private RoadNpcFreshPack(){}
    private static Backend findBackend(){
        if(!ModList.get().isLoaded("entity_model_features")||!ModList.get().isLoaded("entity_texture_features"))return null;
        try{
            return (Backend)Class.forName("dev.aeroprobe.RoadNpcEmf11").getDeclaredConstructor().newInstance();
        }catch(ReflectiveOperationException|LinkageError|RuntimeException unavailable){
            LogUtils.getLogger().debug("Godone NPC authored movement adapter unavailable; retaining native model",unavailable);
            return null;
        }
    }
    static ModelPart bake(EntityRendererProvider.Context context){
        var em=OptionalBackend.INSTANCE;
        if(em!=null)try{return em.bake(context);}
        catch(LinkageError|RuntimeException incompatible){
            LogUtils.getLogger().warn("Godone NPC cannot bind selected EMF player model; using standard bake",incompatible);
        }
        return context.bakeLayer(ModelLayers.PLAYER);
    }
    static boolean ownsPose(PlayerModel<?> model){
        var em=OptionalBackend.INSTANCE;
        if(em!=null)try{return em.animated(model);}
        catch(LinkageError|RuntimeException ignored){}
        return false;
    }
    static Pass begin(FlatRoadPedestrian npc,PlayerModel<FlatRoadPedestrian> model){
        if (!ownsPose(model)) return null;
        var scope=new Pass(npc,model,CURRENT.get());
        CURRENT.set(scope);return scope;
    }
    static Pass current(){return CURRENT.get();}
    record Pass(FlatRoadPedestrian npc,PlayerModel<FlatRoadPedestrian> model,Pass previous)
        implements AutoCloseable {
        @Override public void close(){
            if(previous==null)CURRENT.remove();else CURRENT.set(previous);
        }
    }
}
