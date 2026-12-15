package dev.realwalkers.city;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Runs an opt-in, single-worker generator-only corridor scout in the same singleplayer world. */
final class CommercialCorridorSurvey {
    private record Survey(CommercialCorridor.Result result,double horizontalLength){}
    private MinecraftServer owner;
    private CompletableFuture<Survey> task;
    private ExecutorService worker;
    private final AtomicBoolean stopping=new AtomicBoolean();
    private Path output;
    private boolean considered;
    static void register(){
        var survey=new CommercialCorridorSurvey();
        NeoForge.EVENT_BUS.addListener(survey::tick);
        NeoForge.EVENT_BUS.addListener(survey::stop);
    }
    private void tick(ServerTickEvent.Post event){
        var server=event.getServer();
        if(!CityStartupAdapter.isCanonicalWorld(server)||server.getTickCount()%20!=0)return;
        try{
            if(task!=null && owner==server && task.isDone()){
                var finished=task.join(); task=null;worker.shutdown();worker=null;
                CityStartupAdapter.publish(output,new Gson().toJson(Map.of("phase","CORRIDOR_RECON_ONLY",
                    "horizontalEstimate",finished.horizontalLength(),"route",finished.result())));
                LogUtils.getLogger().info("GODONE_COMMERCIAL_CORRIDOR state={} samples={} waypoints={} no_paving=true",
                    finished.result().state(),finished.result().probed(),finished.result().points().size());
                return;
            }
            if(considered)return;
            String dir=System.getProperty("godone.city.capture.dir","");
            if(!dir.matches("/tmp/[A-Za-z0-9._-]+"))return;
            var base=Path.of(dir);
            var request=base.resolve("commercial-corridor.request");
            var endpoints=base.resolve("commercial-endpoints.json");
            if(!Files.isRegularFile(request,LinkOption.NOFOLLOW_LINKS)||Files.size(request)>128
                ||!Files.isRegularFile(endpoints,LinkOption.NOFOLLOW_LINKS))return;
            considered=true;
            output=base.resolve("commercial-corridor.json");
            if(Files.exists(output))return;
            var args=Files.readString(request).strip().split("\\s+");
            if(args.length!=2)throw new IllegalArgumentException("Expected corridor margin and sample limit");
            int margin=Integer.parseInt(args[0]), limit=Integer.parseInt(args[1]);
            var json=JsonParser.parseString(Files.readString(endpoints)).getAsJsonObject();
            var level=server.overworld();
            if(json.get("seed").getAsLong()!=level.getSeed()
                ||!"TERRITORIES_ONLY_GATE_SURVEY_REQUIRED".equals(json.get("phase").getAsString()))return;
            var p=new Gson().fromJson(json.get("territories"),CommercialCityEndpoints.Plan.class);
            var nativeTerrain=new HashMap<CityPlanner.Point,CommercialCorridor.Sample>();
            var saved=base.resolve("commercial-survey.tsv");
            if(Files.isRegularFile(saved,LinkOption.NOFOLLOW_LINKS)&&Files.size(saved)<1_200_000)
                for(var line:Files.readAllLines(saved)){
                    var f=line.split("\\t");
                    if(f.length!=7||!Boolean.parseBoolean(f[6]))continue;
                    nativeTerrain.put(new CityPlanner.Point(Integer.parseInt(f[0]),Integer.parseInt(f[1])),
                        new CommercialCorridor.Sample(Integer.parseInt(f[2]),Boolean.parseBoolean(f[3]),Boolean.parseBoolean(f[4])));
                }
            var cityLand=new HashSet<CityPlanner.Point>();
            for(var city:List.of(p.first(),p.second()))for(var cell:city.cells())cityLand.add(cell.point());
            var first=p.first().gate().side().from(p.first().gate().point());
            var last=p.second().gate().side().from(p.second().gate().point());
            if(!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator))return;
            // The resolver reads immutable level bounds and synchronized/thread-safe native generator
            // noise, never races the chunk manager's getChunk/queue or modifies live terrain.
            owner=server; worker=Executors.newSingleThreadExecutor(r->{
                var t=new Thread(r,"Godone-commercial-native-recon");t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;
            });
            task=CompletableFuture.supplyAsync(()->{
                var result=CommercialCorridor.scout(first,last,margin,limit,q->{
                    if(stopping.get())throw new CancellationException();
                    if(cityLand.contains(q))return null;
                    var exact=nativeTerrain.get(q);if(exact!=null)return exact;
                    var h=CityStartupAdapter.estimate(level,q.x(),q.z());
                    return h==null?null:new CommercialCorridor.Sample(h.y(),h.water(),h.woods());
                });
                double len=0;var pts=result.points();
                for(int i=1;i<pts.size();i++)len+=16*Math.hypot(pts.get(i).x()-pts.get(i-1).x(),pts.get(i).z()-pts.get(i-1).z());
                return new Survey(result,len);
            },worker);
            LogUtils.getLogger().info("GODONE_COMMERCIAL_CORRIDOR_START margin_chunks={} sample_limit={}",margin,limit);
        }catch(Exception ex){
            if(worker!=null){worker.shutdownNow();worker=null;}
            task=null;LogUtils.getLogger().warn("Commercial corridor scout stopped",ex);
        }
    }
    private void stop(ServerStoppingEvent event){
        stopping.set(true);
        if(task!=null){task.cancel(true);task=null;}
        if(worker!=null){worker.shutdownNow();worker=null;}
        owner=null;considered=false;stopping.set(false);
    }
}
