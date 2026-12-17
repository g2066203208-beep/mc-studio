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
    private record Snapshot(MinecraftServer world,List<TerritoryHundredPlan.Claim> claims,FactionRoadGraph roads,FactionRoadSurface surface){}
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
        FactionRoadGraph roads=null;
        FactionRoadSurface surface=null;
        if(claims.size()==100&&claims.stream().allMatch(c->c.footprint().isEmpty())){
            try{
                roads=FactionRoadGraph.build(claims);
                if (level.getChunkSource().getGenerator() instanceof FlatLevelSource &&
                        "Godone 超平坦".equals(server.getWorldData().getLevelName()))
                    surface=new FactionRoadSurface(roads,claims);
                LogUtils.getLogger().info("GODONE_INTERFACTION_GRAPH realms={} links={} example={}",claims.size(),roads.links().size(),roads.route("realm_001","realm_100"));
            }catch(IllegalStateException ex){
                LogUtils.getLogger().warn("Godone could not safely connect every faction",ex);
            }
        }
        latest=new Snapshot(server,claims,roads,surface);
        TerritoryNaturalSpawns.refreshAtlas(server,claims);
        LogUtils.getLogger().info("GODONE_TERRITORY_ATLAS_LOADED count={}",claims.size());
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent event){
        var s=latest;if(s!=null&&s.world()==event.getServer()){if(s.surface()!=null)s.surface().release(s.world().overworld());latest=null;}
    }
    @SubscribeEvent public static void roadTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event){
        var s=latest;
        if(s!=null&&s.world()==event.getServer()&&s.surface()!=null) s.surface().tick(s.world().overworld());
    }
    public static void refreshTerrain(MinecraftServer server,List<TerritoryHundredPlan.Claim> exact){
        var old=latest;
        if(old!=null&&old.world()==server&&old.surface()==null){
            latest=new Snapshot(server,List.copyOf(exact),null,null);
            TerritoryNaturalSpawns.refreshAtlas(server,exact);
        }
    }
    public static java.util.Optional<FactionRoadGraph> roadNetwork(MinecraftServer server){
        var s=latest;return s!=null&&s.world()==server?java.util.Optional.ofNullable(s.roads()):java.util.Optional.empty();
    }
    public static List<TerritoryHundredPlan.Claim> claims(MinecraftServer server){
        var s=latest;return s!=null&&s.world()==server?s.claims():List.of();
    }
}

