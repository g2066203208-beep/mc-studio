package dev.realwalkers.territory;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/** Simple first pass: block only natural hostile spawning in registered overworld chunk columns. */
@EventBusSubscriber(modid="realwalkers")
public final class TerritoryNaturalSpawns {
    private TerritoryNaturalSpawns() {}
    private static volatile Set<Long> chunks=Set.of();

    @SubscribeEvent public static void load(ServerStartedEvent event) {
        chunks=Set.of();
        var path=event.getServer().getWorldPath(LevelResource.ROOT).resolve("data");
        // Explicit per-save opt-in; never enable protection in unrelated worlds.
        String override=System.getProperty("godone.territoryNaturalSpawnProtection");
        boolean enabled=override==null
            ? Files.isRegularFile(path.resolve("godone-territory-natural-spawns.enabled"))
            : Boolean.parseBoolean(override);
        if(!enabled)return;
        var out=new HashSet<Long>();
        try(var stream=Files.list(path)){
            var files=stream.filter(p->p.getFileName().toString().endsWith("-territory.edges")).limit(65).toList();
            if(files.size()>64)throw new IllegalArgumentException("too many territory files");
            for(var file:files){
                if(Files.size(file)>2_000_000)throw new IllegalArgumentException("territory file format");
                var area=ChunkTerritoryIndex.decode(Files.readAllLines(file));
                for(long k:area)if(!out.add(k))throw new IllegalArgumentException("overlapping factions");
            }
            chunks=Set.copyOf(out);
            LogUtils.getLogger().info("GODONE_TERRITORY_SPAWN chunks={} files={}", chunks.size(),files.size());
        }catch(Exception ex){
            LogUtils.getLogger().warn("Godone natural spawn protection left disabled: territory did not validate",ex);
        }
    }

    static Set<Long> protectedChunks() { return chunks; }

    @SubscribeEvent public static void filter(MobSpawnEvent.SpawnPlacementCheck event) {
        if(chunks.isEmpty()||event.getSpawnType()!=MobSpawnType.NATURAL||
                event.getEntityType().getCategory()!=MobCategory.MONSTER||
                event.getLevel().getLevel().dimension()!=Level.OVERWORLD)return;
        var p=event.getPos();
        if(chunks.contains(ChunkTerritoryIndex.key(p.getX()>>4,p.getZ()>>4)))
            event.setResult(MobSpawnEvent.SpawnPlacementCheck.Result.FAIL);
    }

    @SubscribeEvent public static void stop(ServerStoppingEvent event){chunks=Set.of();}
}
