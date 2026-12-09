package io.github.mcstudio.handsonchest.client;

import com.pockyl.diegesis.impl.StationRegistry;
import com.pockyl.diegesis.api.station.StationType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** CI only. Discover installed real station registrations, including client-only and held stations. */
public final class HandsOnAudit {
    private static final Logger LOG=LoggerFactory.getLogger("MCStudio/HandsOnAudit");
    private static boolean done;
    private static long lastStirSample;
    private static String previousScreen="";
    private HandsOnAudit(){}
    public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null) return;
        String screen=mc.screen==null?"NONE":mc.screen.getClass().getName();
        if(!screen.equals(previousScreen)){
            previousScreen=screen;
            LOG.info("MCSTUDIO_SCREEN {}",screen);
        }
        var station=com.pockyl.diegesis.impl.client.focus.FocusController.get().station();
        if(station!=null && station.isFocused() && station.type().id().toString().equals("handson_delight:cooking_pot") && mc.level.getGameTime()-lastStirSample>=4){
            lastStirSample=mc.level.getGameTime();
            var state=station.state();
            LOG.info("MCSTUDIO_STIR {} {} {} {}",state.getControl("stirring"),state.getControl("spoon_x"),state.getControl("spoon_z"),state.getControl("progress"));
        }
        if(done)return;
        done=true;
        for(StationType type:StationRegistry.all()){
            if(!type.id().getNamespace().startsWith("handson_")) continue;
            if(type.isHeld()){
                for(var item:BuiltInRegistries.ITEM){
                    if(type.matchesHeld(new ItemStack(item))){
                        LOG.info("MCSTUDIO_STATION {} HELD {}",type.id(),BuiltInRegistries.ITEM.getKey(item));
                        break;
                    }
                }
            }else{
                // Scan actual block registry so late suppliers and tags are covered.
                for(var block:BuiltInRegistries.BLOCK){
                    if(type.matches(block.defaultBlockState())){
                        LOG.info("MCSTUDIO_STATION {} BLOCK {}",type.id(),BuiltInRegistries.BLOCK.getKey(block));
                        break;
                    }
                }
            }
        }
        LOG.info("MCSTUDIO_STATION_CATALOG_COMPLETE");
    }
}
