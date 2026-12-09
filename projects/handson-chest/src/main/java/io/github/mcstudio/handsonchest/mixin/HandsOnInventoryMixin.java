package io.github.mcstudio.handsonchest.mixin;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.pockyl.diegesis.api.scene.SceneDefinition;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Runtime compatibility layer: never edits another mod jar. Reuses native Diegesis vanilla panel and input routing. */
@Mixin(targets="com.pockyl.diegesis.impl.client.scene.SceneLibrary",remap=false)
abstract class HandsOnInventoryMixin {
    @Unique private static final Logger MCSTUDIO_LOG=LoggerFactory.getLogger("MCStudio/HandsOnInventory");
    @Unique private static final Set<String> MCSTUDIO_ADDONS=Set.of("handson_vanilla","handson_delight","handson_furniture","handson_fishing","handson_letsdo");
    @Unique private final Map<SceneDefinition,SceneDefinition> mcstudio$cache=new IdentityHashMap<>();
    @Inject(method="scene",at=@At("RETURN"),cancellable=true,remap=false)
    private void mcstudio$inventory(ResourceLocation id,CallbackInfoReturnable<SceneDefinition> cir) {
        SceneDefinition old=cir.getReturnValue();
        if(old==null || !MCSTUDIO_ADDONS.contains(id.getNamespace())) return;
        SceneDefinition changed=mcstudio$cache.get(old);
        if(changed==null){
            try{
                JsonObject json=SceneDefinition.CODEC.encodeStart(JsonOps.INSTANCE,old).getOrThrow().getAsJsonObject();
                json.remove("inventory");
                JsonObject drawer=new JsonObject();
                drawer.addProperty("layout","rows");drawer.addProperty("side","bottom");drawer.addProperty("style","panel");
                drawer.addProperty("always_open",true);drawer.addProperty("compact",false);drawer.addProperty("align",0.5);drawer.addProperty("margin",4);
                if(json.has("inventory_drawer") && json.getAsJsonObject("inventory_drawer").has("carry_size"))
                    drawer.add("carry_size",json.getAsJsonObject("inventory_drawer").get("carry_size"));
                json.add("inventory_drawer",drawer);
                if(json.has("camera")){
                    JsonObject cam=json.getAsJsonObject("camera");cam.remove("inventory");
                    if(cam.has("glances")) {
                        var arr=cam.getAsJsonArray("glances");
                        for(int i=arr.size()-1;i>=0;i--){
                            JsonObject g=arr.get(i).getAsJsonObject();
                            if(g.has("edge") && "bottom".equals(g.get("edge").getAsString())) arr.remove(i);
                        }
                    }
                }
                changed=SceneDefinition.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
                MCSTUDIO_LOG.info("Vanilla 36-slot panel applied to {}",id);
            }catch(RuntimeException ex){
                MCSTUDIO_LOG.error("Could not normalize inventory for {}; original scene retained",id,ex);
                changed=old;
            }
            if(mcstudio$cache.size()>4096)mcstudio$cache.clear();
            mcstudio$cache.put(old,changed);
        }
        cir.setReturnValue(changed);
    }
}
