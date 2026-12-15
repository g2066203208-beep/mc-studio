package dev.realwalkers.city;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Recovery source: wire to the existing Godone NeoForge instance, never install separately. */
public final class CityStartupAdapter {
    public record Request(String id,int x,int z,int chunkCount,int radius,int minimumSpacing){}
    public record Terrain(int x,int z,int y,boolean water,boolean woods,boolean estimated){}
    @FunctionalInterface public interface Planner {
        String serialize(long seed,List<Request> requests, Map<String,List<Terrain>> samples);
    }
    private final Planner planner;
    private final String fileStem;
    private MinecraftServer owner;
    private Path output;
    private List<Request> pending=List.of();
    private final Map<String, Map<Long,Terrain>> columns=new LinkedHashMap<>();
    private int requestsCursor;
    private java.util.concurrent.CompletableFuture<String> layout;
    private final Map<String,Integer> probeCursors=new HashMap<>();
    public CityStartupAdapter(Planner planner){this(planner,"godone-city-layout");}
    private CityStartupAdapter(Planner planner,String stem){this.planner=Objects.requireNonNull(planner);this.fileStem=stem;}

    /** Invoke from the canonical Godone mod constructor after the full source is recovered. */
    public static void register(){register(false);}
    public static void register(boolean preview) {
        var adapter=new CityStartupAdapter((seed,requests,samples)->{
            var jobs=requests.stream().map(r->new CityPlanner.Request(r.id,r.x,r.z,r.chunkCount)).toList();
            var unique=new LinkedHashMap<Long,Terrain>();
            for(var candidates:samples.values())for(var t:candidates){
                long key=((long)t.x<<32)|(t.z&0xffffffffL);
                unique.merge(key,t,(a,b)->a.estimated&&!b.estimated?b:a);
            }
            var tiles=unique.values().stream()
                .map(t->new CityPlanner.Tile(t.x,t.z,t.y,t.water,t.woods)).toList();
            boolean automatic=requests.getFirst().minimumSpacing>0;
            var plan=automatic?CitySiteSelector.select(seed,requests.stream()
                .map(r->new CitySiteSelector.Intent(r.id,r.chunkCount,r.minimumSpacing)).toList(),tiles).plan()
                :CityPlanner.plan(seed,jobs,tiles);
            if(!plan.deferred().isEmpty()||plan.cities().size()!=jobs.size())
                throw new IllegalStateException("deferred cities: "+plan.deferred());
            var estimates=unique.values().stream().filter(Terrain::estimated).toList();
            return new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(Map.of(
                "phase","LAYOUT_ONLY", "placementMode",automatic?"APPROVED_SEED_SEARCH":"FIXED_CENTERS", "surveyRequired",!estimates.isEmpty(),
                "estimatedCells",estimates.stream().map(t->List.of(t.x,t.z)).toList(),"plan",plan));
        },preview?"godone-city-preview":"godone-city-layout");
        var bus=net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        if(Boolean.getBoolean(FlatTerritoryState.FLAG))return; // Isolate the flat territory proof from older world writers.
        if(preview) FlatWallGallery.register();
        CityExpansionRuntime.register(preview);
        VillagerCityAutoBoundary.register(preview);
        ExteriorWallTerrain.register(preview);
        ExteriorWallConstruction.register(preview);
        IntercityRoadConstruction.register(preview);
        if(preview) { RetireInnerWallTrial.register(); TradeTerrainScout.register(); TradeSiteVisit.register(); CommercialEndpointSurvey.register(); CommercialCorridorSurvey.register(); CommercialSingleLineRecon.register(); PlainsEcologyScout.register(); }
        bus.addListener(adapter::start);
        bus.addListener(MechanicalBoundaryState::start);
        bus.addListener(MechanicalBoundaryState::stop);
        bus.addListener(adapter::tick);
        bus.addListener(adapter::stop);
    }

    public static boolean isCanonicalWorld(MinecraftServer server){
        try {
            Path expected=Path.of("saves","AeronauticsDev").toAbsolutePath().normalize();
            Path actual=server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            return actual.equals(expected) && actual.toRealPath().equals(expected)
                && Files.isDirectory(actual,LinkOption.NOFOLLOW_LINKS);
        } catch(IOException|SecurityException ex) {return false;}
    }

    public void start(ServerStartedEvent event){
        var server=event.getServer();
        if(fileStem.equals("godone-city-preview")&&!isCanonicalWorld(server))return;
        CityBoundaryState.clear();
        try {
            var root=server.getWorldPath(LevelResource.ROOT).resolve("data");
            output=root.resolve(fileStem+"-survey-v1.json");
            if(Files.exists(output)){
                if(Files.isRegularFile(output,LinkOption.NOFOLLOW_LINKS)&&Files.size(output)<=8_000_000)
                    CityBoundaryState.useLayout(Files.readString(output),server.overworld().getSeed());
                LogUtils.getLogger().info("Godone city layout: checkpoint exists");return;
            }
            Path input=root.resolve(fileStem+"-centers.tsv");
            if(!Files.isRegularFile(input,LinkOption.NOFOLLOW_LINKS)){LogUtils.getLogger().info("Godone city layout: no configured city bounds");return;}
            if(Files.size(input)>8192)throw new IOException("oversize center list");
            pending=parse(Files.readAllLines(input,StandardCharsets.UTF_8));
            for(var r:pending)columns.put(r.id,new LinkedHashMap<>());
            if(!pending.isEmpty()){owner=server;LogUtils.getLogger().info("Godone city layout: {} configured bounds; survey pending (native columns or provisional vanilla-only estimates)",pending.size());}
            else LogUtils.getLogger().info("Godone city layout: no configured city bounds");
        } catch(Exception ex){ LogUtils.getLogger().warn("Godone city startup survey not armed",ex); }
    }
    public void stop(ServerStoppingEvent event){CityBoundaryState.clear();if(event.getServer()==owner)clear();}
    public void tick(ServerTickEvent.Post event){
        var server=event.getServer();
        if(server!=owner||server.getTickCount()%5!=0||server.getCurrentSmoothedTickTime()>45)return;
        ServerLevel level=server.overworld();
        try {
            if(layout==null){
            // Eight already loaded chunk lookups per 5 ticks. Missing chunks are revisited;
            // no tickets, getChunk(), block placement or duplicate worlds.
            for(int k=0;k<8;k++){
                var r=pending.get(requestsCursor++%pending.size());
                var ready=columns.get(r.id);
                int side=2*r.radius+1, count=side*side;
                if(ready.size()==count)continue;
                int i=Math.floorMod(probeCursors.merge(r.id,1,Integer::sum)-1,count);
                int x=r.x+i%side-r.radius,z=r.z+i/side-r.radius;
                long key=((long)x<<32)|(z&0xffffffffL);
                if(ready.containsKey(key))continue;
                var c=level.getChunkSource().getChunkNow(x,z);
                if(c==null){
                    var estimate=estimate(level,x,z);
                    if(estimate!=null){ready.put(key,estimate);break;} // at most one native noise column per slice
                    continue;
                }
                int bx=x*16+8,bz=z*16+8;
                int y=c.getHeight(Heightmap.Types.WORLD_SURFACE,bx&15,bz&15);
                if(y<level.getMinBuildHeight()||y>=level.getMaxBuildHeight())continue;
                var top=new BlockPos(bx,y,bz);
                ready.put(key,new Terrain(x,z,y,c.getFluidState(top).is(FluidTags.WATER),
                    c.getNoiseBiome(bx>>2,y>>2,bz>>2).is(BiomeTags.IS_FOREST),false));
            }
            if(pending.stream().anyMatch(r->columns.get(r.id).size()!=(2*r.radius+1)*(2*r.radius+1)))return;
            var complete=new LinkedHashMap<String,List<Terrain>>();
            columns.forEach((id,points)->complete.put(id,points.values().stream()
                .sorted(Comparator.comparingInt(Terrain::x).thenComparingInt(Terrain::z)).toList()));
            var requests=pending;
            var immutable=Collections.unmodifiableMap(complete);
            long seed=level.getSeed();
            layout=java.util.concurrent.CompletableFuture.supplyAsync(()->planner.serialize(seed,requests,immutable));
            return;
            }
            if(!layout.isDone())return;
            String document=layout.join();
            if(document==null||document.isBlank()||document.length()>8_000_000)throw new IOException("invalid plan document");
            boolean published=publish(output,document);
            if(published)CityBoundaryState.useLayout(document,level.getSeed());
            LogUtils.getLogger().info(published?"Godone city layout survey saved; no terrain was edited"
                :"Godone city layout: checkpoint already exists; left unchanged");
            clear();
        } catch(Exception ex){
            clear();LogUtils.getLogger().warn("Godone city startup layout not published",ex);
        }
    }
    /** Only accept an ordinary, registered vanilla Overworld profile. Native base
     *  noise still omits terrain features and player edits, so output is preliminary. */
    static Terrain estimate(ServerLevel level,int x,int z){
        var cache=level.getChunkSource();
        if(!Level.OVERWORLD.equals(level.dimension())||level.getMinBuildHeight()!=-64
          ||level.getHeight()!=384||level.getSeaLevel()!=63
          ||!(cache.getGenerator() instanceof NoiseBasedChunkGenerator g)
          ||!g.generatorSettings().is(NoiseGeneratorSettings.OVERWORLD))return null;
        int bx=x*16+8,bz=z*16+8;
        var state=cache.randomState();
        var column=g.getBaseColumn(bx,bz,level,state);
        for(int y=level.getMaxBuildHeight()-1;y>=level.getMinBuildHeight();y--){
            var top=column.getBlock(y);
            if(top.isAir())continue;
            var fluid=top.getFluidState();
            if(!fluid.isEmpty()&&!fluid.is(FluidTags.WATER))return null;
            boolean forest=g.getBiomeSource().getNoiseBiome(bx>>2,y>>2,bz>>2,state.sampler()).is(BiomeTags.IS_FOREST);
            return new Terrain(x,z,y,fluid.is(FluidTags.WATER),forest,true);
        }
        return null;
    }

    static boolean publish(Path output,String document) throws IOException {
        if(Files.exists(output,LinkOption.NOFOLLOW_LINKS))return false;
        var temporary=Files.createTempFile(output.getParent(),"godone-city-plan-",".pending");
        try {
            Files.writeString(temporary,document,StandardCharsets.UTF_8);
            try(var channel=FileChannel.open(temporary,StandardOpenOption.WRITE)){channel.force(true);}
            // Same-directory hard link atomically publishes the fully written file,
            // with strict no-replacement behavior even if another writer raced us.
            try{Files.createLink(output,temporary);return true;}
            catch(FileAlreadyExistsException concurrent){return false;}
        } finally {Files.deleteIfExists(temporary);}
    }

    private void clear(){if(layout!=null&&!layout.isDone())layout.cancel(false);layout=null;owner=null;pending=List.of();columns.clear();probeCursors.clear();requestsCursor=0;}
    static List<Request> parse(List<String> rows){
        var accepted=new ArrayList<Request>();var ids=new HashSet<String>();
        for(String row:rows){
            if(row.isBlank()||row.stripLeading().startsWith("#"))continue;
            String[] f=row.strip().split("\\s+");
            boolean automatic=f.length==7&&f[0].equals("auto");
            int base=automatic?1:0;
            if((!automatic&&f.length!=5)||accepted.size()>=16||!f[base].matches("[a-z0-9_]{1,32}")||!ids.add(f[base]))
                throw new IllegalArgumentException("invalid center row");
            int x=Integer.parseInt(f[base+1]),z=Integer.parseInt(f[base+2]);
            int n=Integer.parseInt(f[base+3]),r=Integer.parseInt(f[base+4]);
            int spacing=automatic?Integer.parseInt(f[base+5]):0;
            if(Math.abs((long)x)>1_874_900||Math.abs((long)z)>1_874_900||r<1||r>20
                ||n<1||n>(2*r+1)*(2*r+1)||(automatic&&(spacing<1||spacing>256))
                ||(!accepted.isEmpty()&&automatic!=(accepted.getFirst().minimumSpacing>0)))
                throw new IllegalArgumentException("invalid bounds or mixed placement modes");
            accepted.add(new Request(f[base],x,z,n,r,spacing));
        }
        return List.copyOf(accepted);
    }
}
