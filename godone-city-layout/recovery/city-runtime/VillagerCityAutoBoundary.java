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
                    LogUtils.getLogger().info("GODONE_VILLAGER_AUTO_DEFERRED no_large_pastoral_footprint");
                    return;
                }
                var c=r.orElseThrow();
                var doc=new Gson().toJson(Map.of("phase","LAYOUT_ONLY","placementMode","AUTO_PASTORAL_COHESIVE_TERRITORY",
                    "surveyRequired",true,"site",c.site(),"plan",c.plan()));
                if(CityStartupAdapter.publish(output,doc)){
                    CityBoundaryState.useLayout(doc,s.overworld().getSeed());
                    publishFootprint(output.getParent(),c.plan());
                    var city=c.plan().cities().getFirst();
                    LogUtils.getLogger().info("GODONE_VILLAGER_AUTO_BOUNDARY_READY chunks={} edges={} water={} wooded={} mode=PRELIMINARY_NO_BLOCK_WRITES",
                        city.cells().size(),city.enclosure().size(),c.water(),c.woods());
                }
                return;
            }
            if(attempted)return;
            attempted=true;owner=s;
            var dir=s.getWorldPath(LevelResource.ROOT).resolve("data");
            output=dir.resolve("godone-villager-cohesive-territory-v3.json");
            if(Files.isRegularFile(output,LinkOption.NOFOLLOW_LINKS)){
                var doc=Files.readString(output);
                CityBoundaryState.useLayout(doc,s.overworld().getSeed());
                var existing=new Gson().fromJson(com.google.gson.JsonParser.parseString(doc).getAsJsonObject().get("plan"),CityPlanner.Plan.class);
                publishFootprint(output.getParent(),existing);
                return;
            }
            var level=s.overworld();var pos=level.getSharedSpawnPos();
            long seed=level.getSeed();
            int size=CommercialCityEndpoints.drawSize(seed,ID,500,600);
            worker=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"Godone-villager-natural-boundary");t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;});
            var former=dir.resolve("godone-villager-pastoral-boundary-v2.json");
            if(Files.isRegularFile(former,LinkOption.NOFOLLOW_LINKS)){
                var old=com.google.gson.JsonParser.parseString(Files.readString(former)).getAsJsonObject();
                var plan=new Gson().fromJson(old.get("plan"),CityPlanner.Plan.class);
                var site=new Gson().fromJson(old.get("site"),PlainsEcologyScout.Site.class);
                if(plan.seed()!=seed)throw new IllegalStateException("Pastoral survey belongs to another seed");
                job=CompletableFuture.supplyAsync(()->TerritoryShape.compact(plan,p->surveyReserve(level,p),500,600)
                    .map(result->candidate(site,result)),worker);
            }else job=CompletableFuture.supplyAsync(()->choose(level,seed,pos.getX()>>4,pos.getZ()>>4,size),worker);
            LogUtils.getLogger().info("GODONE_VILLAGER_AUTO_START required_chunks={} derived_from_spawn=true",size);
        }catch(Exception ex){
            if(worker!=null){worker.shutdownNow();worker=null;}job=null;
            LogUtils.getLogger().warn("Founding village boundary failed safely, no world edits",ex);
        }
    }
    private static Optional<Candidate> choose(ServerLevel level,long seed,int x,int z,int size){
        var nativeSettings=level.getChunkSource();
        if(!(nativeSettings.getGenerator() instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator generator))
            return Optional.empty();
        var sampler=nativeSettings.randomState().sampler();
        var land=new ArrayList<CityPlanner.Tile>();
        var eco=new ArrayList<FirstTownEcology.GroundTile>();
        var raw=new HashMap<CityPlanner.Point,CityStartupAdapter.Terrain>();
        int radius=17;
        for(int dz=-radius;dz<=radius;dz++)for(int dx=-radius;dx<=radius;dx++){
            if(Thread.currentThread().isInterrupted())throw new CancellationException();
            var t=PlainsEcologyScout.estimate(level,x+dx,z+dz);
            if(t!=null)raw.put(new CityPlanner.Point(t.x(),t.z()),t);
        }
        final var target=new CityPlanner.Point(x,z);
        int minimum=Integer.MAX_VALUE,maximum=Integer.MIN_VALUE,waterTotal=0;
        for(var e:raw.entrySet()){
            var p=e.getKey();var t=e.getValue();
            var biome=generator.getBiomeSource().getNoiseBiome(t.x()*4+2,t.y()>>2,t.z()*4+2,sampler);
            boolean flowers=biome.is(net.minecraft.world.level.biome.Biomes.FLOWER_FOREST);
            // A flower-forest biome is not entirely mature woodland. Reserve blocks of
            // the biome for parks/woodland; no tree felling is implied anywhere.
            boolean reserveWood=t.woods()&&(!flowers||Math.floorMod(Math.floorDiv(t.x(),4)+2*Math.floorDiv(t.z(),4),5)==0);
            int slope=0;
            for(var d:CityPlanner.Side.values()){
                var neighbor=raw.get(d.from(p));
                if(neighbor!=null&&!neighbor.water())slope=Math.max(slope,Math.abs(t.y()-neighbor.y()));
            }
            land.add(new CityPlanner.Tile(t.x(),t.z(),t.y(),t.water(),reserveWood));
            if(t.water())waterTotal++;
            else {minimum=Math.min(minimum,t.y());maximum=Math.max(maximum,t.y());}
            if(Math.abs(t.x()-x)<=5&&Math.abs(t.z()-z)<=5)
                eco.add(new FirstTownEcology.GroundTile(p,t.y(),slope,t.water()?FirstTownEcology.Ground.WATER:
                    reserveWood?FirstTownEcology.Ground.WOOD:FirstTownEcology.Ground.OPEN));
        }
        var plane=FirstTownEcology.plan(eco,Math.min(120,size));
        var core=plane.map(FirstTownEcology.Parish::core).orElse(target);
        var result=CityPlanner.plan(seed,List.of(new CityPlanner.Request(ID,core.x(),core.z(),size)),land);
        if(result.cities().size()!=1||!result.deferred().isEmpty())return Optional.empty();
        var cells=result.cities().getFirst().cells();
        int water=(int)cells.stream().filter(c->c.use()==CityPlanner.Use.WATER_RESERVE).count();
        int woods=(int)cells.stream().filter(c->c.use()==CityPlanner.Use.WOODLAND_RESERVE).count();
        if(water+woods>size*0.45)return Optional.empty();
        var site=new PlainsEcologyScout.Site(core.x(),core.z(),maximum,minimum,0,raw.size()-waterTotal,
            waterTotal,raw.size(),16*Math.hypot(core.x()-x,core.z()-z));
        return TerritoryShape.compact(result,p->surveyReserve(level,p),500,600).map(plan->candidate(site,plan));
    }
    private static void publishFootprint(Path data,CityPlanner.Plan plan)throws java.io.IOException {
        var file=data.resolve("godone-villager-exterior-wall-footprint-v1.json");
        if(Files.isRegularFile(file))return;
        var owned=plan.cities().getFirst().cells().stream().map(CityPlanner.Cell::point)
            .collect(java.util.stream.Collectors.toSet());
        var modules=ExteriorWallModules.footprint(owned);
        if(modules.isEmpty()){
            LogUtils.getLogger().warn("GODONE_OUTER_WALL_DEFERRED invalid footprint or illegal interior");
            return;
        }
        var result=modules.orElseThrow();
        var document=new java.util.LinkedHashMap<String,Object>();
        document.put("status","FOOTPRINT_ONLY");
        document.put("modules",result);
        document.put("seed",plan.seed());
        document.put("holes",0);
        document.put("gate",plan.cities().getFirst().gate());
        if(CityStartupAdapter.publish(file,new Gson().toJson(document)))
            LogUtils.getLogger().info("GODONE_OUTER_WALL_FOOTPRINT modules={} columns={} no_block_writes=true",
                result.size(),result.stream().mapToInt(m->m.pieces().size()).sum());
    }
    private static Candidate candidate(PlainsEcologyScout.Site site,CityPlanner.Plan plan){
        var cells=plan.cities().getFirst().cells();
        return new Candidate(site,plan,(int)cells.stream().filter(c->c.use()==CityPlanner.Use.WATER_RESERVE).count(),
            (int)cells.stream().filter(c->c.use()==CityPlanner.Use.WOODLAND_RESERVE).count());
    }
    private static CityPlanner.Cell surveyReserve(ServerLevel l,CityPlanner.Point p){
        var t=PlainsEcologyScout.estimate(l,p.x(),p.z());
        return t==null?null:new CityPlanner.Cell(p,t.y(),t.water()?CityPlanner.Use.WATER_RESERVE:CityPlanner.Use.WOODLAND_RESERVE);
    }
    private void stop(ServerStoppingEvent e){
        if(job!=null){job.cancel(true);job=null;}
        if(worker!=null){worker.shutdownNow();worker=null;}
        if(owner==e.getServer())CityBoundaryState.clear();
        owner=null;attempted=false;
    }
}
