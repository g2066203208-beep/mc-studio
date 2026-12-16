package dev.realwalkers.territory;

import com.mojang.logging.LogUtils;
import dev.realwalkers.SettlementMap;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Explicit demo installation; the saved claims and renderer are independent of the flag afterward. */
@EventBusSubscriber(modid="realwalkers")
public final class TerritoryHundredRuntime {
    private record Snapshot(MinecraftServer world,List<TerritoryHundredPlan.Claim> claims){}
    private static volatile Snapshot latest;
    private TerritoryHundredRuntime(){}
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void start(ServerStartedEvent event){
        var server=event.getServer();var level=server.overworld();
        var map=SettlementMap.get(level);var claims=map.atlasClaims();
        if(Boolean.getBoolean("godone.territory100")&&claims.isEmpty()){
            if(!(level.getChunkSource().getGenerator() instanceof FlatLevelSource)
                    || !"Godone 超平坦".equals(server.getWorldData().getLevelName())) {
                LogUtils.getLogger().warn("GODONE_TERRITORY100 refused: not the authorized superflat save");return;
            }
            try{
                var spawn=level.getSharedSpawnPos();var occupied=map.occupiedChunksForPlanning();
                var plan=TerritoryHundredPlan.make(level.getSeed(),(spawn.getX()>>4)+24,(spawn.getZ()>>4)+24,occupied::contains);
                if(!map.installTerritoryHundred(plan))throw new IllegalStateException("claims overlap or count limit");
                level.getDataStorage().save();
                claims=map.atlasClaims();
                LogUtils.getLogger().info("GODONE_TERRITORY100_SAVED count={} claimed_chunks={} icons={}",
                    claims.size(),claims.stream().mapToInt(TerritoryHundredPlan.Claim::size).sum(),claims.stream().map(TerritoryHundredPlan.Claim::banner).distinct().count());
            }catch(Exception e){LogUtils.getLogger().error("GODONE_TERRITORY100 failed; do not treat as saved",e);}
        }
        latest=new Snapshot(server,claims);
        LogUtils.getLogger().info("GODONE_TERRITORY_ATLAS_LOADED count={}",claims.size());
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event){
        var s=latest;if(s!=null&&s.world()==event.getServer())latest=null;
    }
    public static List<TerritoryHundredPlan.Claim> claims(MinecraftServer server){
        var s=latest;return s!=null&&s.world()==server?s.claims():List.of();
    }
}
