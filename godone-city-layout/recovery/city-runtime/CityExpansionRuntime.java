package dev.realwalkers.city;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Opt-in, read-only city expansion. Shares the canonical integrated-server instance. */
public final class CityExpansionRuntime {
    public record Request(String founder,String next,int size,int spacing,int radius,TradeJourneyPlanner.Rules trade){}
    public record Waypoint(double x,double y,double z){}
    public record Snapshot(CityPlanner.Plan plan,List<Waypoint> road,int maxRise,TradeJourneyPlanner.Journey outbound,TradeJourneyPlanner.Journey inbound,TradeJourneyPlanner.Rules tradeRules,List<TradePavingPlan.Paver> pavement){}
    private static volatile Snapshot snapshot;
    public static Snapshot snapshot(){return snapshot;}
    private MinecraftServer owner;
    private Request request;
    private CityPlanner.Plan existing;
    private Path output;
    private CityPlanner.Point anchor;
    private final Map<CityPlanner.Point,CityPlanner.Tile> terrain=new LinkedHashMap<>();
    private final Set<CityPlanner.Point> blocked=new HashSet<>();
    private final Set<CityPlanner.Point> mixedShore=new HashSet<>();
    private int cursor,cycles,lastSurveySize=-1,lastAttemptTick;
    private CompletableFuture<CityExpansionPlanner.Expansion> pending;
    private final boolean preview;
    private CityExpansionPlanner.Expansion selected;
    private final Map<RoadSurfacePlanner.Point,RoadSurfacePlanner.Terrain> fine=new HashMap<>();
    private List<CityPlanner.Point> fineChunks;
    private int fineCursor;
    private CompletableFuture<Optional<List<RoadSurfacePlanner.Step>>> refined;
    private CityExpansionRuntime(boolean preview){this.preview=preview;}
    public static void register(boolean preview){
        var m=new CityExpansionRuntime(preview);
        var bus=net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(m::start);bus.addListener(m::tick);bus.addListener(m::stop);
    }
    private void start(ServerStartedEvent event){
        var server=event.getServer();
        if(preview&&!CityStartupAdapter.isCanonicalWorld(server))return;
        try {
            var data=server.getWorldPath(LevelResource.ROOT).resolve("data");
            var cfg=data.resolve(preview?"godone-city-preview-expansion.tsv":"godone-city-expansion.tsv");
            if(!Files.isRegularFile(cfg,LinkOption.NOFOLLOW_LINKS)||Files.size(cfg)>256)return;
            request=parse(Files.readString(cfg));
            var baseline=data.resolve(preview?"godone-city-preview-survey-v1.json":"godone-city-layout-survey-v1.json");
            if(!Files.isRegularFile(baseline,LinkOption.NOFOLLOW_LINKS)||Files.size(baseline)>8_000_000)return;
            var json=JsonParser.parseString(Files.readString(baseline)).getAsJsonObject();
            var plan=new Gson().fromJson(json.get("plan"),CityPlanner.Plan.class);
            if(plan.seed()!=server.overworld().getSeed()||!plan.deferred().isEmpty())return;
            var founder=plan.cities().stream().filter(c->c.id().equals(request.founder())).findFirst().orElseThrow();
            // A test preview may have a second unbuilt fixture. Real established cities are all retained.
            existing=preview?new CityPlanner.Plan(plan.seed(),List.of(founder),List.of()):plan;
            anchor=founder.anchor();
            var rules=request.trade();
            String key=rules==null?"":("-"+rules.horseBlocksPerSecond()+"-"+rules.daylightTicks()+"-"+rules.riseTicks()+"-"+rules.turnTicks());
            output=data.resolve(rules!=null?(preview?"godone-city-preview-trade-v3":"godone-city-trade-v3")+key+".json"
                :preview?"godone-city-preview-expansion-v1.json":"godone-city-expansion-v1.json");
            if(Files.isRegularFile(output,LinkOption.NOFOLLOW_LINKS)&&Files.size(output)<8_000_000){
                var saved=new Gson().fromJson(Files.readString(output),Snapshot.class);
                if(saved!=null&&saved.plan()!=null&&saved.plan().seed()==plan.seed()&&!saved.road().isEmpty()
                  && saved.plan().cities().stream().anyMatch(c->c.equals(founder))
                  && saved.plan().cities().stream().anyMatch(c->c.id().equals(request.next()))
                  && Objects.equals(saved.tradeRules(),request.trade())){
                    snapshot=saved;LogUtils.getLogger().info("GODONE_CITY_EXPANSION_REOPEN path_points={}",saved.road().size());
                }
                return;
            }
            owner=server;
            LogUtils.getLogger().info("GODONE_CITY_EXPANSION_START existing={} radius={} candidate_size={}",existing.cities().size(),request.radius(),request.size());
        }catch(Exception ex){LogUtils.getLogger().warn("Godone expansion not armed",ex);}
    }
    private static Request parse(String s) {
        var a=s.strip().split("\\s+");
        if((a.length!=5&&a.length!=9)||!a[0].matches("[a-z0-9_]{1,32}")||!a[1].matches("[a-z0-9_]{1,32}")||a[0].equals(a[1]))throw new IllegalArgumentException("Use: founder-id next-id size spacing radius [horse-speed-samples-csv daylight-ticks rise-ticks turn-ticks]");
        var trade=a.length==5?null:new TradeJourneyPlanner.Rules(TradeJourneyPlanner.representativeHorseSpeed(Arrays.stream(a[5].split(",",-1)).map(Double::parseDouble).toList()),Integer.parseInt(a[6]),Integer.parseInt(a[7]),Integer.parseInt(a[8]));
        var r=new Request(a[0],a[1],Integer.parseInt(a[2]),Integer.parseInt(a[3]),Integer.parseInt(a[4]),trade);
        new CitySiteSelector.Intent(r.next(),r.size(),r.spacing());
        if(r.radius()<3||r.radius()>(trade==null?24:256)||r.spacing()>r.radius())throw new IllegalArgumentException("invalid radius");
        return r;
    }
    private void tick(ServerTickEvent.Post event){
        var server=event.getServer();
        if(server!=owner||server.getTickCount()%8!=0||server.getCurrentSmoothedTickTime()>48)return;
        try{
            if(pending==null){
                var level=server.overworld();
                int side=request.radius()*2+1,n=side*side;
                for(int a=0;a<48;a++,cursor++){
                    int i=cursor%n,x=anchor.x()+i%side-request.radius(),z=anchor.z()+i/side-request.radius();
                    var point=new CityPlanner.Point(x,z);
                    if(terrain.containsKey(point))continue;
                    var t=measure(level,x,z);
                    if(t!=null)terrain.put(t.point(),t);
                }
                if(cursor>=(cycles+1)*n)cycles++;
                if(request.trade()==null&&cycles<2&&terrain.size()<n)return;
                if(request.trade()!=null&&terrain.size()<Math.max(1,request.spacing()))return;
                if(terrain.size()<=lastSurveySize || (lastSurveySize>=0&&server.getTickCount()-lastAttemptTick<100))return;
                lastSurveySize=terrain.size();lastAttemptTick=server.getTickCount();
                var samples=List.copyOf(terrain.values());var obstacles=Set.copyOf(blocked);
                var siteBlocked=new HashSet<>(blocked);
                siteBlocked.addAll(mixedShore);
                var siteExclusions=Set.copyOf(siteBlocked);
                final var in=request;final var initial=existing;
                pending=CompletableFuture.supplyAsync(()->CityExpansionPlanner.append(initial,in.founder(),
                    new CitySiteSelector.Intent(in.next(),in.size(),in.spacing()),samples,siteExclusions,(plan,from,to,rows)->{
                        var result=IntercityRoadPlanner.route(plan,from,to,rows,obstacles,IntercityRoadPlanner.Options.gentle());
                        if(result.status()!=IntercityRoadPlanner.Status.FOUND)return Optional.empty();
                        int bends=0;
                        for(int k=2;k<result.path().size();k++){
                            var p=result.path().get(k-2);var q=result.path().get(k);
                            if(p.x()!=q.x()&&p.z()!=q.z())bends++;
                        }
                        long roadCost=result.distanceChunks()*16L+bends*4L+result.maxRise()*8L;
                        if(in.trade()!=null){
                            double estimatedTicks=Math.max(0,result.distanceChunks()*16-16)*20.0/in.trade().horseBlocksPerSecond();
                            double target=in.trade().daylightTicks()*2.5;
                            // Prefer a natural long route rather than deliberately stretching a nearby link.
                            // Only the surveyed block-level itinerary is authoritative.
                            roadCost+=Math.round(Math.abs(estimatedTicks-target));
                        }
                        return Optional.of(new CityExpansionPlanner.Road(result.path(),roadCost,result.maxRise()));
                    }));
                return;
            }
            if(!pending.isDone())return;
            if(selected==null){
                selected=pending.join();
                LogUtils.getLogger().info("GODONE_CITY_EXPANSION_RESULT state={} sampled={} rough={} sites={} gates={}",selected.status(),terrain.size(),blocked.size(),selected.sitesTried(),selected.gatesTried());
                if(selected.road().isEmpty()){resetAttempt();return;}
                // Survey flank cells too; the fine centerline itself stays within the approved corridor.
                var grid=new LinkedHashSet<CityPlanner.Point>();
                for(var pt:selected.road().orElseThrow().chunks())
                    for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)grid.add(new CityPlanner.Point(pt.x()+dx,pt.z()+dz));
                fineChunks=List.copyOf(grid);
            }
            if(refined==null){
                for(int r=0;r<4&&fineCursor<fineChunks.size();r++,fineCursor++)
                    measureFine(server.overworld(),fineChunks.get(fineCursor));
                if(fineCursor<fineChunks.size())return;
                var from=selected.plan().cities().stream().filter(c->c.id().equals(request.founder())).findFirst().orElseThrow();
                var to=selected.plan().cities().stream().filter(c->c.id().equals(request.next())).findFirst().orElseThrow();
                var a=gateGrid(from.gate(),1);var b=gateGrid(to.gate(),1);
                var fineSnapshot=Map.copyOf(fine);var coarse=Set.copyOf(selected.road().orElseThrow().chunks());
                refined=CompletableFuture.supplyAsync(()->RoadSurfacePlanner.route(a,b,fineSnapshot,coarse,5,150000));
                return;
            }
            if(!refined.isDone())return;
            var verification=refined.join();
            if(verification.isEmpty()){
                LogUtils.getLogger().info("GODONE_CITY_EXPANSION_DEFERRED no_verified_five_block_road measured_columns={}",fine.size());
                resetAttempt();return;
            }
            var road=selected.road().orElseThrow();
            var from=selected.plan().cities().stream().filter(c->c.id().equals(request.founder())).findFirst().orElseThrow();
            var to=selected.plan().cities().stream().filter(c->c.id().equals(request.next())).findFirst().orElseThrow();
            var path=verification.orElseThrow();
            var line=new ArrayList<Waypoint>();
            line.add(gate(from.gate(),path.getFirst().y()));
            for(var step:path){
                line.add(new Waypoint(step.point().x()+.5,step.y()+1.12,step.point().z()+.5));
            }
            line.add(gate(to.gate(),path.getLast().y()));
            TradeJourneyPlanner.Journey outbound=null,inbound=null;
            if(request.trade()!=null){
                outbound=TradeJourneyPlanner.plan(path,request.trade(),this::overnightBay).orElse(null);
                inbound=TradeJourneyPlanner.plan(path.reversed(),request.trade(),this::overnightBay).orElse(null);
                if(outbound==null||inbound==null){
                    LogUtils.getLogger().info("GODONE_TRADE_ROAD_DEFERRED no_verified_three_day_roundtrip_route");
                    resetAttempt();return;
                }
            }
            List<TradePavingPlan.Paver> paved=List.of();
            if(request.trade()!=null){
                var cityCells=new HashSet<CityPlanner.Point>();
                for(var city:selected.plan().cities())
                    for(var parcel:city.cells())cityCells.add(parcel.point());
                var footprint=TradePavingPlan.plan(path,fine,cityCells);
                if(footprint.isEmpty()){
                    LogUtils.getLogger().info("GODONE_TRADE_ROAD_DEFERRED reserved_or_unverified_paving_footprint");
                    resetAttempt();return;
                }
                paved=footprint.orElseThrow();
            }
            var made=new Snapshot(selected.plan(),line,road.maxRise(),outbound,inbound,request.trade(),paved);
            if(CityStartupAdapter.publish(output,new Gson().toJson(made))){
                snapshot=made;
                LogUtils.getLogger().info("GODONE_CITY_EXPANSION_SAVED cities={} road_chunks={} fine_points={} corridor_width=5 max_chunk_rise={} NO_BLOCK_WRITES",made.plan().cities().size(),road.chunks().size(),line.size(),made.maxRise());
            }
            owner=null;
        }catch(Exception ex){owner=null;LogUtils.getLogger().warn("Godone expansion safely aborted",ex);}
    }
    private boolean overnightBay(RoadSurfacePlanner.Step step){
        for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++){
            var p=new RoadSurfacePlanner.Point(step.point().x()+dx,step.point().z()+dz);
            var t=fine.get(p);
            if(t==null||!t.dryAndUnobstructed()||t.y()!=step.y())return false;
        }
        return true;
    }
    private void resetAttempt(){
        pending=null;selected=null;refined=null;fineChunks=null;fineCursor=0;fine.clear();
    }
    private Waypoint gate(CityPlanner.Edge e,int surveyedSurfaceY){
        var p=e.point();var south=e.side()==CityPlanner.Side.SOUTH;var north=e.side()==CityPlanner.Side.NORTH;
        var east=e.side()==CityPlanner.Side.EAST;var west=e.side()==CityPlanner.Side.WEST;
        return new Waypoint(p.x()*16+(east?16:west?0:8),surveyedSurfaceY+1.12,p.z()*16+(south?16:north?0:8));
    }
    private static RoadSurfacePlanner.Point gateGrid(CityPlanner.Edge edge,int outward){
        var p=edge.point();int x=p.x()*16+8,z=p.z()*16+8;
        switch(edge.side()){
            case NORTH -> z=p.z()*16-outward;
            case SOUTH -> z=p.z()*16+15+outward;
            case WEST -> x=p.x()*16-outward;
            case EAST -> x=p.x()*16+15+outward;
        }
        return new RoadSurfacePlanner.Point(x,z);
    }
    private void measureFine(ServerLevel level,CityPlanner.Point p){
        var c=level.getChunkSource().getChunkNow(p.x(),p.z());if(c==null)return;
        for(int x=0;x<16;x++)for(int z=0;z<16;z++){
            int y=c.getHeight(Heightmap.Types.WORLD_SURFACE,x,z);
            if(y<level.getMinBuildHeight()||y>=level.getMaxBuildHeight()-2)continue;
            var pos=new BlockPos(p.x()*16+x,y,p.z()*16+z);
            var top=c.getBlockState(pos);
            boolean natural=top.is(net.minecraft.tags.BlockTags.DIRT)||top.is(net.minecraft.tags.BlockTags.SAND)
                ||top.is(Blocks.STONE)||top.is(Blocks.GRAVEL)||top.is(Blocks.SNOW)||top.is(Blocks.SNOW_BLOCK)||top.is(Blocks.ANDESITE)
                ||top.is(Blocks.DIORITE)||top.is(Blocks.GRANITE)||top.is(Blocks.COARSE_DIRT)||top.is(Blocks.TUFF);
            boolean dry=natural&&c.getFluidState(pos).isEmpty()&&c.getBlockState(pos.above()).isAir()
                && c.getBlockState(pos.above(2)).isAir()
                && (request.trade()==null || c.getBlockState(pos.above(3)).isAir());
            fine.put(new RoadSurfacePlanner.Point(pos.getX(),pos.getZ()),new RoadSurfacePlanner.Terrain(y,dry));
        }
    }
    private CityPlanner.Tile measure(ServerLevel level,int x,int z){
        var c=level.getChunkSource().getChunkNow(x,z);
        if(c==null)return null;
        int[] heights=new int[9];int j=0,wet=0;boolean woods=false;
        for(int ox:new int[]{3,8,12})for(int oz:new int[]{3,8,12}){
            int y=c.getHeight(Heightmap.Types.WORLD_SURFACE,ox,oz);
            if(y<level.getMinBuildHeight()||y>=level.getMaxBuildHeight())return null;
            var pos=new BlockPos(x*16+ox,y,z*16+oz);var block=c.getBlockState(pos);
            if(c.getFluidState(pos).is(FluidTags.WATER)||block.is(Blocks.ICE)||block.is(Blocks.PACKED_ICE)||block.is(Blocks.FROSTED_ICE))wet++;
            woods|=c.getNoiseBiome(pos.getX()>>2,y>>2,pos.getZ()>>2).is(BiomeTags.IS_FOREST)
                ||block.is(net.minecraft.tags.BlockTags.LEAVES)||block.is(net.minecraft.tags.BlockTags.LOGS);
            heights[j++]=y;
        }
        int center=heights[4];Arrays.sort(heights);
        if(heights[8]-heights[0]>7)blocked.add(new CityPlanner.Point(x,z));
        if(wet>0)mixedShore.add(new CityPlanner.Point(x,z));
        return new CityPlanner.Tile(x,z,center,wet>=3,woods);
    }
    private void stop(ServerStoppingEvent e){
        snapshot=null; owner=null;
        if(pending!=null)pending.cancel(false);
        if(refined!=null)refined.cancel(false);
    }
}
