package dev.realwalkers.city;

import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Sizes two territories with original noise + saved chunks; does not build or claim either city. */
final class CommercialEndpointSurvey {
    private static final int R=20, WIDTH=R*2+1, COUNT=WIDTH*WIDTH;
    private MinecraftServer owner;
    private List<CityPlanner.Request> requests;
    private final Map<CityPlanner.Point,CityPlanner.Tile> known=new HashMap<>();
    private final Set<CityPlanner.Point> rough=new HashSet<>(), nativeActual=new HashSet<>();
    private Path output;
    private int index;
    static void register(){
        var site=new CommercialEndpointSurvey();
        NeoForge.EVENT_BUS.addListener(site::start);
        NeoForge.EVENT_BUS.addListener(site::tick);
        NeoForge.EVENT_BUS.addListener(site::stop);
    }
    private void start(ServerStartedEvent e){
        try{
            if(!CityStartupAdapter.isCanonicalWorld(e.getServer()))return;
            String dir=System.getProperty("godone.city.capture.dir","");
            if(!dir.matches("/tmp/[A-Za-z0-9._-]+"))return;
            var p=Path.of(dir,"commercial-endpoints.request");
            if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>1024)return;
            var lines=Files.readAllLines(p);if(lines.size()!=2)return;
            var r=new ArrayList<CityPlanner.Request>();
            for(String l:lines){
                var row=l.strip().split("\\s+");if(row.length!=4)return;
                int size=CommercialCityEndpoints.requestedSize(e.getServer().overworld().getSeed(),row[0],row[3]);
                r.add(new CityPlanner.Request(row[0],Integer.parseInt(row[1]),Integer.parseInt(row[2]),size));
            }
            output=Path.of(dir,"commercial-endpoints.json");if(Files.exists(output))return;
            var measurements=Path.of(dir,"measured-tiles.tsv");
            if(Files.isRegularFile(measurements,LinkOption.NOFOLLOW_LINKS)&&Files.size(measurements)<500_000)
                for(String s:Files.readAllLines(measurements)){
                    var f=s.split("\\t");if(f.length!=6)throw new IllegalArgumentException("Expected six measured fields");
                    var t=new CityPlanner.Tile(Integer.parseInt(f[0]),Integer.parseInt(f[1]),Integer.parseInt(f[2]),
                        Boolean.parseBoolean(f[3]),Boolean.parseBoolean(f[4]));
                    known.put(t.point(),t); nativeActual.add(t.point());
                    if(Integer.parseInt(f[5])>7)rough.add(t.point());
                }
            requests=List.copyOf(r);owner=e.getServer();
            LogUtils.getLogger().info("GODONE_COMMERCIAL_ENDPOINTS_START sizes=({}, {}) measured={}",r.get(0).chunkCount(),r.get(1).chunkCount(),nativeActual.size());
        }catch(Exception ex){owner=null;LogUtils.getLogger().warn("Commercial endpoints not armed",ex);}
    }
    private void tick(ServerTickEvent.Post e){
        if(owner!=e.getServer()||owner==null||owner.getCurrentSmoothedTickTime()>46)return;
        try{
            long until=System.nanoTime()+2_500_000L;
            for(int budget=0;index<COUNT*2&&budget<8&&System.nanoTime()<until;budget++,index++){
                var city=requests.get(index/COUNT);int v=index%COUNT;
                int x=city.centerX()+v%WIDTH-R,z=city.centerZ()+v/WIDTH-R;
                var p=new CityPlanner.Point(x,z);
                if(known.containsKey(p))continue;
                var h=CityStartupAdapter.estimate(owner.overworld(),x,z);
                if(h!=null)known.put(p,new CityPlanner.Tile(x,z,h.y(),h.water(),h.woods()));
            }
            if(index<COUNT*2)return;
            var server=owner;owner=null;
            var seed=server.overworld().getSeed();
            var archived=known.values().stream().sorted(Comparator.comparingInt(CityPlanner.Tile::x)
                .thenComparingInt(CityPlanner.Tile::z)).map(t->t.x()+"\t"+t.z()+"\t"+t.y()+"\t"+t.water()+"\t"+t.wooded()+"\t"
                +rough.contains(t.point())+"\t"+nativeActual.contains(t.point())).toList();
            CityStartupAdapter.publish(output.resolveSibling("commercial-survey.tsv"),String.join("\n",archived));
            var pair=CommercialCityEndpoints.define(seed,requests.get(0),requests.get(1),known.values(),rough);
            if(pair.isEmpty()){
                LogUtils.getLogger().info("GODONE_COMMERCIAL_ENDPOINTS_DEFERRED tiles={}",known.size());return;
            }
            var p=pair.orElseThrow();
            long a=p.first().cells().stream().filter(c->nativeActual.contains(c.point())).count();
            long b=p.second().cells().stream().filter(c->nativeActual.contains(c.point())).count();
            var result=Map.of("phase","TERRITORIES_ONLY_GATE_SURVEY_REQUIRED","seed",server.overworld().getSeed(),
                "territories",p,"measuredFirst",a,"measuredSecond",b);
            CityStartupAdapter.publish(output,new Gson().toJson(result));
            LogUtils.getLogger().info("GODONE_COMMERCIAL_ENDPOINTS_READY chunks_first={} chunks_second={} measured_first={} measured_second={} no_block_writes=true",
                p.first().cells().size(),p.second().cells().size(),a,b);
        }catch(Exception ex){owner=null;LogUtils.getLogger().warn("Commercial endpoint survey stopped",ex);}
    }
    private void stop(ServerStoppingEvent e){owner=null;}
}
