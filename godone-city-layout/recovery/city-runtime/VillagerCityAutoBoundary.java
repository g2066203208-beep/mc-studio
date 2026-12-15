package dev.realwalkers.city;

import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Automatic founding-city border in a ReTerraForged world: terrain-derived, once per seed, no construction. */
final class VillagerCityAutoBoundary {
    private static final String ID="villager_founding";
    record Candidate(PlainsEcologyScout.Site site, CityPlanner.Plan plan, int water,int woods) {}
    private final boolean preview;
    private MinecraftServer owner;
    private ExecutorService worker;
    private CompletableFuture<Optional<Candidate>> job;
    private Path output;
    private boolean attempted;
    private VillagerCityAutoBoundary(boolean preview){this.preview=preview;}
    static void register(boolean preview){
        var a=new VillagerCityAutoBoundary(preview);
        NeoForge.EVENT_BUS.addListener(a::tick);NeoForge.EVENT_BUS.addListener(a::stop);
    }
    private void tick(ServerTickEvent.Post e){
        var s=e.getServer();
        if(!ModList.get().isLoaded("reterraforged")||s.getTickCount()%20!=0
           ||s.getPlayerCount()==0||(preview&&!CityStartupAdapter.isCanonicalWorld(s)))return;
        try{
            if(job!=null&&s==owner&&job.isDone()){
                var r=job.join();job=null;worker.shutdown();worker=null;
                if(r.isEmpty()){
                    LogUtils.getLogger().info("GODONE_VILLAGER_AUTO_DEFERRED no_large_plains_ecology");
                    return;
                }
                var c=r.orElseThrow();
                var doc=new Gson().toJson(Map.of("phase","LAYOUT_ONLY","placementMode","AUTO_PLAINS_FIRST_VILLAGER",
                    "surveyRequired",true,"site",c.site(),"plan",c.plan()));
                if(CityStartupAdapter.publish(output,doc)){
                    CityBoundaryState.useLayout(doc,s.overworld().getSeed());
                    var city=c.plan().cities().getFirst();
                    LogUtils.getLogger().info("GODONE_VILLAGER_AUTO_BOUNDARY_READY chunks={} edges={} water={} wooded={} mode=PRELIMINARY_NO_BLOCK_WRITES",
                        city.cells().size(),city.enclosure().size(),c.water(),c.woods());
                }
                return;
            }
            if(attempted)return;
            attempted=true;owner=s;
            var dir=s.getWorldPath(LevelResource.ROOT).resolve("data");
            output=dir.resolve("godone-villager-auto-boundary-v1.json");
            if(Files.isRegularFile(output,LinkOption.NOFOLLOW_LINKS)){
                CityBoundaryState.useLayout(Files.readString(output),s.overworld().getSeed());
                return;
            }
            var level=s.overworld();var pos=level.getSharedSpawnPos();
            long seed=level.getSeed();
            int size=CommercialCityEndpoints.drawSize(seed,ID,500,600);
            worker=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"Godone-villager-natural-boundary");t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;});
            job=CompletableFuture.supplyAsync(()->choose(level,seed,pos.getX()>>4,pos.getZ()>>4,size),worker);
            LogUtils.getLogger().info("GODONE_VILLAGER_AUTO_START required_chunks={} derived_from_spawn=true",size);
        }catch(Exception ex){
            if(worker!=null){worker.shutdownNow();worker=null;}job=null;
            LogUtils.getLogger().warn("Founding village boundary failed safely, no world edits",ex);
        }
    }
    private static Optional<Candidate> choose(ServerLevel level,long seed,int x,int z,int size){
        var search=PlainsEcologyScout.scan(level,x,z,192);
        var cache=new HashMap<CityPlanner.Point,Optional<CityStartupAdapter.Terrain>>();
        for(var area:search.sites()){
            var dry=new ArrayList<CityPlanner.Tile>();
            var land=new ArrayList<CityPlanner.Tile>();
            var eco=new ArrayList<FirstTownEcology.GroundTile>();
            int rad=17;
            for(int dz=-rad;dz<=rad;dz++)for(int dx=-rad;dx<=rad;dx++){
                if(Thread.currentThread().isInterrupted())throw new CancellationException();
                var p=new CityPlanner.Point(area.x()+dx,area.z()+dz);
                var h=cache.computeIfAbsent(p,q->Optional.ofNullable(PlainsEcologyScout.estimate(level,q.x(),q.z()))).orElse(null);
                if(h==null)continue;
                var t=new CityPlanner.Tile(h.x(),h.z(),h.y(),h.water(),h.woods());
                land.add(t);
                var ground=h.water()?FirstTownEcology.Ground.WATER:h.woods()?FirstTownEcology.Ground.WOOD:FirstTownEcology.Ground.OPEN;
                // Single sample per chunk: do not present this as a measured slope or a placement clearance.
                eco.add(new FirstTownEcology.GroundTile(p,h.y(),0,ground));
                if(!h.water()&&!h.woods()&&Math.abs(h.y()-area.minDryY())<18)dry.add(t);
            }
            if(dry.size()<size*0.60)continue;
            var core=FirstTownEcology.plan(eco,size);
            if(core.isEmpty())continue;
            var picked=core.orElseThrow().core();
            var set=CityPlanner.plan(seed,List.of(new CityPlanner.Request(ID,picked.x(),picked.z(),size)),land);
            if(set.cities().size()!=1||!set.deferred().isEmpty())continue;
            var cells=set.cities().getFirst().cells();
            int water=(int)cells.stream().filter(c->c.use()==CityPlanner.Use.WATER_RESERVE).count();
            int woods=(int)cells.stream().filter(c->c.use()==CityPlanner.Use.WOODLAND_RESERVE).count();
            if(water>0&&woods>0&&water+woods<=size*0.40)return Optional.of(new Candidate(area,set,water,woods));
        }
        return Optional.empty();
    }
    private void stop(ServerStoppingEvent e){
        if(job!=null){job.cancel(true);job=null;}
        if(worker!=null){worker.shutdownNow();worker=null;}
        if(owner==e.getServer())CityBoundaryState.clear();
        owner=null;attempted=false;
    }
}
