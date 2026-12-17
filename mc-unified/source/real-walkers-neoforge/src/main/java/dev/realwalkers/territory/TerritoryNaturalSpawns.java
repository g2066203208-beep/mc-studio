package dev.realwalkers.territory;

import com.mojang.logging.LogUtils;
import dev.realwalkers.SettlementMap;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Spawn protection for the five official mainland realms, using the same exact chunks as the saved atlas. */
@EventBusSubscriber(modid="realwalkers")
public final class TerritoryNaturalSpawns {
    private static final Set<String> MAINLAND=Set.of("realm_001","realm_002","realm_003","realm_004","realm_005");
    private static volatile Mask active=new Mask(null,Set.of(),Set.of());
    private record Mask(MinecraftServer owner,Set<Long> atlas,Set<Long> legacy) {
        Set<Long> chunks(){return atlas.isEmpty()?legacy:atlas;}
    }
    private TerritoryNaturalSpawns(){}

    @SubscribeEvent(priority=EventPriority.LOWEST) public static void load(ServerStartedEvent event){
        var server=event.getServer();
        refreshAtlas(server,SettlementMap.get(server.overworld()).atlasClaims());
        if(active.owner==server&&!active.atlas.isEmpty())return;
        var path=server.getWorldPath(LevelResource.ROOT).resolve("data");
        // Only old custom maps need this opt-in. Official saved mainland masks are authoritative.
        String override=System.getProperty("godone.territoryNaturalSpawnProtection");
        boolean enabled=override==null?Files.isRegularFile(path.resolve("godone-territory-natural-spawns.enabled")):Boolean.parseBoolean(override);
        if(!enabled)return;
        var out=new HashSet<Long>();
        try(var stream=Files.list(path)){
            var files=stream.filter(p->p.getFileName().toString().endsWith("-territory.edges")).limit(65).toList();
            if(files.size()>64)throw new IllegalArgumentException("too many territory files");
            for(var file:files){
                if(Files.size(file)>2_000_000)throw new IllegalArgumentException("territory file format");
                for(long k:ChunkTerritoryIndex.decode(Files.readAllLines(file)))if(!out.add(k))throw new IllegalArgumentException("overlapping factions");
            }
            if(active.owner==server&&active.atlas.isEmpty())active=new Mask(server,Set.of(),Set.copyOf(out));
            LogUtils.getLogger().info("GODONE_TERRITORY_SPAWN source=legacy chunks={} files={}",out.size(),files.size());
        }catch(Exception ex){
            LogUtils.getLogger().warn("Godone legacy natural spawn protection left disabled: territory did not validate",ex);
        }
    }

    public static void refreshAtlas(MinecraftServer server,List<TerritoryHundredPlan.Claim> claims){
        if(server==null||!server.isSameThread())return;
        var next=atlasChunks(claims);var previous=active;
        if(previous.owner==server&&previous.atlas.equals(next))return;
        active=new Mask(server,next,previous.owner==server?previous.legacy:Set.of());
        if(!next.isEmpty())LogUtils.getLogger().info("GODONE_TERRITORY_SPAWN source=official_atlas chunks={}",next.size());
    }

    static Set<Long> atlasChunks(List<TerritoryHundredPlan.Claim> claims){
        var out=new HashSet<Long>();var seen=new HashSet<String>();
        for(var claim:claims){
            if(!MAINLAND.contains(claim.id())||!seen.add(claim.id()))continue;
            if(claim.footprint().isEmpty()){
                long area=(long)claim.width()*claim.depth();
                if(claim.width()<=0||claim.depth()<=0||area<500||area>600)continue;
                for(int z=0;z<claim.depth();z++)for(int x=0;x<claim.width();x++){
                    out.add(ChunkTerritoryIndex.key(claim.minX()+x,claim.minZ()+z));
                }
            }else if(claim.footprint().size()>=500&&claim.footprint().size()<=600){
                for(long raw:claim.footprint()){
                    var c=new ChunkPos(raw);out.add(ChunkTerritoryIndex.key(c.x,c.z));
                }
            }
        }
        return Set.copyOf(out);
    }

    static Set<Long> protectedChunks(ServerLevel level){
        var current=active;
        return level.dimension().equals(Level.OVERWORLD)&&current.owner==level.getServer()?current.chunks():Set.of();
    }

    static boolean official(ServerLevel level){
        var current=active;
        return level.dimension().equals(Level.OVERWORLD)&&current.owner==level.getServer()&&!current.atlas.isEmpty();
    }

    public static boolean protects(ServerLevel level,BlockPos p){
        return protectedChunks(level).contains(ChunkTerritoryIndex.key(p.getX()>>4,p.getZ()>>4));
    }

    static boolean automatic(MobSpawnType reason){
        return switch(reason){
            case NATURAL,CHUNK_GENERATION,STRUCTURE,SPAWNER,TRIAL_SPAWNER,MOB_SUMMONED,JOCKEY,EVENT,CONVERSION,REINFORCEMENT,TRIGGERED,PATROL->true;
            case BREEDING,BUCKET,SPAWN_EGG,COMMAND,DISPENSER->false;
        };
    }

    static boolean nativeHostile(EntityType<?> type){
        // Don't treat God's quest actors as ordinary hostile wildlife even if they use the monster cap.
        return type.getCategory()==MobCategory.MONSTER&&!"realwalkers".equals(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace());
    }

    private static boolean reject(ServerLevel level,EntityType<?> type,MobSpawnType reason,BlockPos p){
        return nativeHostile(type)&&(official(level)?automatic(reason):reason==MobSpawnType.NATURAL)&&protects(level,p);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST) public static void filter(MobSpawnEvent.SpawnPlacementCheck e){
        if(reject(e.getLevel().getLevel(),e.getEntityType(),e.getSpawnType(),e.getPos()))
            e.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST) public static void filterPosition(MobSpawnEvent.PositionCheck e){
        if(reject(e.getLevel().getLevel(),e.getEntity().getType(),e.getSpawnType(),e.getEntity().blockPosition()))
            e.setResult(MobSpawnEvent.PositionCheck.Result.FAIL);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST) public static void finalizeSpawn(FinalizeSpawnEvent e){
        // Also covers vanilla automatic paths that skip the earlier spawn-placement event.
        if(reject(e.getLevel().getLevel(),e.getEntity().getType(),e.getSpawnType(),e.getEntity().blockPosition()))
            e.setSpawnCancelled(true);
    }

    @SubscribeEvent public static void stop(ServerStoppingEvent event){
        if(active.owner==event.getServer())active=new Mask(null,Set.of(),Set.of());
    }
}
