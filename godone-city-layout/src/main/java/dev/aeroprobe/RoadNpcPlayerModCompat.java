package dev.aeroprobe;

import com.mojang.logging.LogUtils;
import dev.realwalkers.city.FlatRoadPedestrian;
import java.util.function.BooleanSupplier;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.ModConfigSpec;

/** Optional bridges: never require a player profile, connection or borrowed inventory. */
final class RoadNpcPlayerModCompat {
    private static final String CURIOS="curios";
    private static final BooleanSupplier SHAPE=shapePreference();
    private static boolean warned;
    private RoadNpcPlayerModCompat(){}
    static boolean bodyAllowed(){return SHAPE.getAsBoolean();}
    private static BooleanSupplier shapePreference(){
        if(!ModList.get().isLoaded("wildfire_gender"))return ()->true;
        try{
            var type=Class.forName("com.wildfire.main.config.GeneralClientConfig");
            var instance=type.getField("INSTANCE").get(null);
            if(type.getField("disableRendering").get(instance) instanceof ModConfigSpec.BooleanValue pref)
                return ()->{try{return !pref.get();}catch(IllegalStateException notLoaded){return true;}};
        }catch(ReflectiveOperationException|LinkageError err){
            LogUtils.getLogger().debug("Godone could not read the optional Wildfire global rendering setting",err);
        }
        return ()->true;
    }
    @SuppressWarnings("unchecked")
    static RenderLayer<FlatRoadPedestrian,PlayerModel<FlatRoadPedestrian>> curios(RoadNpcRenderer owner){
        if(!ModList.get().isLoaded(CURIOS))return null;
        try{
            var type=Class.forName("top.theillusivec4.curios.client.render.CuriosLayer").asSubclass(RenderLayer.class);
            return (RenderLayer<FlatRoadPedestrian,PlayerModel<FlatRoadPedestrian>>)
                   type.getConstructor(RenderLayerParent.class).newInstance(owner);
        }catch(ReflectiveOperationException|LinkageError|ClassCastException err){
            if(!warned){warned=true;LogUtils.getLogger().warn("Godone could not attach the optional Curios renderer",err);}
            return null;
        }
    }
}
