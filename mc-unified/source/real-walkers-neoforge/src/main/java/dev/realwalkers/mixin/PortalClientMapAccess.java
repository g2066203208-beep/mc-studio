package dev.realwalkers.mixin;

import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ClientLevel.class)
public interface PortalClientMapAccess {
    @Invoker("getAllMapData") Map<MapId,MapItemSavedData> realwalkers$getPortalMaps();
    @Invoker("addMapData") void realwalkers$addPortalMaps(Map<MapId,MapItemSavedData> maps);
}
