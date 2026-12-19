package dev.realwalkers;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

@EventBusSubscriber(modid="realwalkers",value=Dist.CLIENT)
final class LineageClient {
    private static final Map<UUID,CharacterLineage> PLAYERS=new HashMap<>();
    private LineageClient(){}
    static void accept(CharacterLineageAccess.Sync p){
        var lineage=CharacterLineage.byId(p.id());
        if(lineage==CharacterLineage.UNSET)PLAYERS.remove(p.actor());else PLAYERS.put(p.actor(),lineage);
    }
    static CharacterLineage read(LivingEntity actor){
        if(actor instanceof WalkerPlayerView view)return view.lineage();
        if(actor instanceof Walker w)return w.lineage();
        return PLAYERS.getOrDefault(actor.getUUID(),CharacterLineage.UNSET);
    }
    @SubscribeEvent static void logout(ClientPlayerNetworkEvent.LoggingOut e){PLAYERS.clear();}
}
