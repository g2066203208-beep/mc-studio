package dev.realwalkers.city;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Bounded, opt-in reconnaissance using world generator columns. Does not request chunks. */
final class TradeTerrainScout {
    record Patch(int x,int z,int distanceChunks,int dryOpen,int highLow,int minY,int maxY) {}
    private MinecraftServer owner;
    private List<CityPlanner.Point> targets=List.of();
    private Path result;
    private final List<Patch> patches=new ArrayList<>();
    private final List<CityStartupAdapter.Terrain> reading=new ArrayList<>();
    private int index, point;
    static void register(){
        var work=new TradeTerrainScout();
        NeoForge.EVENT_BUS.addListener(work::start);
        NeoForge.EVENT_BUS.addListener(work::tick);
        NeoForge.EVENT_BUS.addListener(work::stop);
    }
    private void start(ServerStartedEvent e){
        try{
            if(!CityStartupAdapter.isCanonicalWorld(e.getServer()))return;
            String dir=System.getProperty("godone.city.capture.dir","");
            if(!dir.matches("/tmp/[A-Za-z0-9._-]+"))return;
            var markers=Path.of(dir);
            var request=markers.resolve("trade-scout.request");
            result=markers.resolve("trade-scout.json");
            if(!Files.isRegularFile(request,LinkOption.NOFOLLOW_LINKS)||Files.size(request)>160||Files.exists(result))return;
            var row=Files.readString(request).strip().split("\\s+");
            if(row.length!=3||!row[0].matches("[a-z0-9_]{1,32}"))return;
            int lower=Integer.parseInt(row[1]),upper=Integer.parseInt(row[2]);
            if(lower<30||upper<lower||upper>4096)return;
            var srv=e.getServer();
            var baseline=srv.getWorldPath(LevelResource.ROOT).resolve("data/godone-city-preview-survey-v1.json");
            var base=JsonParser.parseString(Files.readString(baseline)).getAsJsonObject();
            var plan=new Gson().fromJson(base.get("plan"),CityPlanner.Plan.class);
            if(plan.seed()!=srv.overworld().getSeed())return;
            var origin=plan.cities().stream().filter(c->c.id().equals(row[0])).findFirst().orElseThrow().anchor();
            var list=new LinkedHashSet<CityPlanner.Point>();
            for(int r:new int[]{lower,(lower+upper)/2,upper})
                for(int i=0;i<16;i++){
                    double a=i*2*Math.PI/16;
                    list.add(new CityPlanner.Point(origin.x()+(int)Math.round(r*Math.cos(a)),
                        origin.z()+(int)Math.round(r*Math.sin(a))));
                }
            center=origin;
            targets=List.copyOf(list); patches.clear(); reading.clear(); index=point=0; owner=srv;
            LogUtils.getLogger().info("GODONE_TRADE_RECON_START targets={} no_block_writes=true",targets.size());
        }catch(Exception ex){owner=null;LogUtils.getLogger().warn("Cannot arm Godone trade reconnaissance",ex);}
    }
    private CityPlanner.Point center;
    private void tick(ServerTickEvent.Post e){
        var srv=e.getServer();
        if(srv!=owner || srv.getCurrentSmoothedTickTime()>45)return;
        try{
            var t=targets.get(index);
            var h=CityStartupAdapter.estimate(srv.overworld(),t.x()+((point%3)-1)*2,t.z()+((point/3)-1)*2);
            if(h==null){
                owner=null;
                LogUtils.getLogger().info("GODONE_TRADE_RECON_DEFERRED unsupported_generator_or_column");
                return;
            }
            reading.add(h);
            if(++point<9)return;
            int min=reading.stream().mapToInt(CityStartupAdapter.Terrain::y).min().orElseThrow();
            int max=reading.stream().mapToInt(CityStartupAdapter.Terrain::y).max().orElseThrow();
            int dry=(int)reading.stream().filter(p->!p.water()&&!p.woods()).count();
            patches.add(new Patch(t.x(),t.z(),(int)Math.round(Math.hypot(t.x()-center.x(),t.z()-center.z())),dry,max-min,min,max));
            point=0;reading.clear();
            if(++index<targets.size())return;
            owner=null;
            var sites=patches.stream().filter(p->p.dryOpen()==9&&p.highLow()<=8)
                .sorted(Comparator.comparingInt(Patch::highLow).thenComparingInt(Patch::distanceChunks)).toList();
            CityStartupAdapter.publish(result,new Gson().toJson(Map.of("phase","NATIVE_NOISE_RECON_ONLY","checked",patches.size(),"sites",sites,"all",patches)));
            LogUtils.getLogger().info("GODONE_TRADE_RECON_OK sample_columns={} candidates={} NO_BLOCK_WRITES",patches.size()*9,sites.size());
        }catch(Exception ex){owner=null;LogUtils.getLogger().warn("Trade reconnaissance stopped",ex);}
    }
    private void stop(ServerStoppingEvent e){owner=null;}
}
