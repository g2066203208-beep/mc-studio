package dev.realwalkers.territory;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.realwalkers.territory.CapitalCarriageRoutes.*;

@EventBusSubscriber(modid="realwalkers")
public final class CapitalCarriageConstruction {
    private static final Map<MinecraftServer,Job> JOBS=new IdentityHashMap<>();
    private static final TicketType<Long> TICKET=TicketType.create("godone_carriage_streets",Long::compareTo);
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private CapitalCarriageConstruction(){}
    static boolean running(MinecraftServer s){return JOBS.containsKey(s);}
    static int begin(ServerLevel l){
        if(!l.getServer().isSameThread()||running(l.getServer()))return 0;
        var g=CapitalInteriorSurvey.geometry(l).orElseThrow();
        var gates=new ArrayList<>(g.baseline().gates());
        gates.addAll(CapitalAuxiliaryGates.gates(l));
        var chunks=new HashSet<ChunkPos>();
        for(var c:g.interior())chunks.add(new ChunkPos(c.x(),c.z()));
        var d=CapitalConstruction.surveyData(l);
        var rows=d.recover(g,l.getSeed());if(!d.complete||rows.isEmpty())return 0;
        var legacy=CapitalInteriorSurvey.assemble(l,g,rows);
        var main=new HashSet<VillageCapitalInteriorPlan.Cell>();legacy.plan().gatePaths().values().forEach(main::addAll);
        var palace=CapitalOrganicStreets.selectPalace(rows,g.plaza(),main);
        var city=VillageCapitalInteriorPlan.plan(l.getSeed(),rows.values(),g.plaza(),legacy.gates(),g.interior()::contains,palace);
        var occupied=new HashSet<VillageCapitalInteriorPlan.Cell>();
        var protectedPlots=new HashSet<VillageCapitalInteriorPlan.Cell>();
        VillageCapitalInteriorPlan.Cell farm=null;
        for(var site:CapitalDistrictLayout.sites(city,rows,palace,l.getSeed())){
            occupied.addAll(site.parcels());
            if(site.place()==VillageCapitalInteriorPlan.Place.FARM)farm=site.anchor();
            if(site.place()==VillageCapitalInteriorPlan.Place.FARM||site.place()==VillageCapitalInteriorPlan.Place.BATH)
                protectedPlots.addAll(site.parcels());
        }
        protectedPlots.addAll(palace.grounds());
        for(var park:CapitalGardenCourts.plan(rows,city,occupied,g.plaza(),farm,l.getSeed()))protectedPlots.add(park.land());
        for(var row:rows.values())if(row.use()==VillageCapitalInteriorPlan.Use.PROTECTED)protectedPlots.add(row.cell());
        for(var c:protectedPlots)chunks.remove(new ChunkPos(c.x(),c.z()));
        var market=new Point(g.plaza().x()*16+8,g.plaza().z()*16+8);
        var entrances=new ArrayList<CapitalCarriageRoutes.Gate>();
        for(var gate:gates){
            int dx=market.x()-gate.x(),dz=market.z()-gate.z();
            int dir=gate.alongX()?(dz>=0?1:3):(dx>=0?0:2);
            var p=new Point(gate.x(),gate.z());
            if(entrances.stream().anyMatch(q->q.stop().equals(p)))continue;
            for(int u=-10;u<=10;u++)for(int v=-10;v<=10;v++){
                int x=p.x()+u,z=p.z()+v;
                if(g.ward().contains(x+.5,g.ward().core(),z+.5))chunks.add(new ChunkPos(x>>4,z>>4));
            }
            entrances.add(new Gate("gate-"+p.x()+"-"+p.z(),p,dir));
        }
        if(entrances.size()<2)return 0;
        JOBS.put(l.getServer(),new Job(l,g,market,entrances,chunks));
        return chunks.size();
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var j=JOBS.get(e.getServer());if(j==null)return;
        try{if(j.tick()){j.drop();JOBS.remove(e.getServer());}}
        catch(Exception ex){j.drop();JOBS.remove(e.getServer());LOG.error("GODONE_CARRIAGE_STOP",ex);}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){
        var j=JOBS.remove(e.getServer());if(j!=null){j.drop();if(j.search!=null)j.search.cancel(true);}
    }
    private static int price(LevelChunk c,BlockPos p){
        for(int y=1;y<=4;y++)if(!c.getBlockState(p.above(y)).isAir())return 0;
        return floor(c,p);
    }
    private static boolean preservedDeck(BlockState s){return s.is(Blocks.OAK_PLANKS)||s.is(Blocks.SPRUCE_PLANKS)||s.is(Blocks.STRIPPED_SPRUCE_LOG)||s.is(Blocks.PACKED_MUD);}
    private static int floor(LevelChunk c,BlockPos p){
        var s=c.getBlockState(p);if(c.getBlockEntity(p)!=null||!s.getFluidState().isEmpty())return 0;
        if(s.is(Blocks.BRICKS)||s.is(Blocks.POLISHED_ANDESITE)||s.is(Blocks.ANDESITE)||s.is(Blocks.COBBLESTONE)||
            s.is(Blocks.STONE_BRICKS)||s.is(Blocks.CRACKED_STONE_BRICKS)||s.is(Blocks.SMOOTH_STONE)||s.is(Blocks.POLISHED_GRANITE)||
            s.is(Blocks.CHISELED_STONE_BRICKS)||s.is(Blocks.PACKED_MUD)||preservedDeck(s))return 1;
        if(s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.GRAVEL)||s.is(Blocks.DIRT_PATH))return 5;
        return 0;
    }
    private static final List<String> JAMB=List.of("polished_andesite","polished_andesite","stone_bricks","stone_bricks");
    private static final int[] DX={1,0,-1,0}, DZ={0,1,0,-1};
    private record Layout(Plan route,Map<ChunkPos,Map<Point,BlockState>> streets,
                          Map<ChunkPos,List<CapitalGateThroatSelector.Edit>> trim,Set<String> singleLane){}
    private static Layout design(List<Gate> entries,Point market,Map<Point,Integer> survey,
                                 Map<Point,CapitalGateThroatSelector.Column> columns){
        var work=new LinkedHashMap<ChunkPos,Map<Point,BlockState>>();
        var trim=new LinkedHashMap<ChunkPos,List<CapitalGateThroatSelector.Edit>>();
        var corrected=new ArrayList<Gate>();
        for(var gate:entries){
            var start=gate.stop();
            // Check the gate's complete local passage independently from longer cross-city routing.
            // Repairs are limited to matching one-per-side generated pier profiles around saved portals.
            var inner=new Point(start.x()+10*DX[gate.inward()],start.z()+10*DZ[gate.inward()]);
            var local=CapitalGateThroatSelector.select(gate,inner,(x,z)->survey.getOrDefault(new Point(x,z),0),
                (x,z)->columns.get(new Point(x,z)),JAMB,3,4);
            if(local.isPresent()){
                var fix=local.get();corrected.add(fix.correctedGate());
                for(var a:fix.edits()){
                    var pt=a.at();trim.computeIfAbsent(new ChunkPos(pt.x()>>4,pt.z()>>4),k->new ArrayList<>()).add(a);
                    survey.put(pt,columns.get(pt).floorPrice());
                }
            }else corrected.add(gate);
        }
        Ground ground=(x,z)->survey.getOrDefault(new Point(x,z),0);
        var primary=network(corrected,market,ground,3,4);
        var joins=new ArrayList<>(primary.joins());var blocked=new ArrayList<String>();var single=new TreeSet<String>();
        for(var gate:corrected){
            if(!primary.blocked().contains(gate.id()))continue;
            // Never advertise two-lane traffic here. A 5-wide branch with 7-wide bends can
            // serve a single vehicle; actual Trotting-Wagons driving remains separate QA.
            var p2=network(List.of(gate),market,ground,2,3);
            if(p2.fullNetwork()){joins.addAll(p2.joins());single.add(gate.id());}
            else blocked.add(gate.id());
        }
        var p=new Plan(joins,blocked);
        if(!p.fullNetwork()||p.joins().size()<2)return new Layout(p,work,trim,single);
        var marks=new HashMap<Point,Integer>();
        for(var j:p.joins())for(var center:j.route().centers()){
            for(int u=-4;u<=4;u++)for(int v=-4;v<=4;v++){
                var pt=new Point(center.x()+u,center.z()+v);
                if(j.route().paving().contains(pt))marks.merge(pt,Math.max(Math.abs(u),Math.abs(v)),Math::min);
            }
        }
        marks.forEach((pt,d)->{
            BlockState b=(d<=2?Blocks.BRICKS:d==3?Blocks.POLISHED_ANDESITE:Blocks.COBBLESTONE).defaultBlockState();
            if((pt.x()>>4)==(market.x()>>4)&&(pt.z()>>4)==(market.z()>>4))return;
            work.computeIfAbsent(new ChunkPos(pt.x()>>4,pt.z()>>4),k->new HashMap<>()).put(pt,b);
        });
        return new Layout(p,work,trim,single);
    }
    private static boolean isExpected(ServerLevel l,CapitalGateThroatSelector.Edit a,BlockPos p){
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(l.getBlockState(p).getBlock()).toString()
            .equals("minecraft:"+a.expectedBlock());
    }
    private static final class Job {
        final ServerLevel l;final CapitalInteriorSurvey.Geometry g;final Point market;final List<Gate> gates;
        final NavigableMap<Long,ChunkPos> chunks=new TreeMap<>();final Map<Point,Integer> survey=new HashMap<>();
        final Map<Point,CapitalGateThroatSelector.Column> columns=new HashMap<>();
        CompletableFuture<Layout> search;Layout layout;ChunkPos ticket;int wait,painted,trimmed;
        final int y;
        Job(ServerLevel l,CapitalInteriorSurvey.Geometry g,Point m,List<Gate> gates,Set<ChunkPos> c){
            this.l=l;this.g=g;this.market=m;this.gates=List.copyOf(gates);y=g.ward().core()-1;
            c.forEach(k->chunks.put(k.toLong(),k));
        }
        void drop(){if(ticket!=null){l.getChunkSource().removeRegionTicket(TICKET,ticket,0,ticket.toLong());ticket=null;}}
        boolean tick(){
            if(chunks.isEmpty()){
                if(search==null){
                    var snapshot=new HashMap<>(survey);var jamb=Map.copyOf(columns);
                    search=CompletableFuture.supplyAsync(()->design(gates,market,snapshot,jamb));return false;
                }
                if(layout==null){
                    if(!search.isDone())return false;
                    layout=search.join();
                    LOG.info("GODONE_CARRIAGE_CLEARANCE links={} singleLane={} blocked={}",layout.route.joins().stream().map(j->j.from()+":"+j.route().centers().size()).toList(),layout.singleLane,layout.route.blocked());
                    for(var entry:layout.trim.entrySet()){
                        var c=entry.getKey();var nativeChunk=l.getChunk(c.x,c.z);
                        // Recheck every expected profile before cutting either protrusion.
                        for(var a:entry.getValue()){
                            var pt=a.at();var at=new BlockPos(pt.x(),y+a.heightAboveRoad(),pt.z());
                            if(!isExpected(l,a,at)||nativeChunk.getBlockEntity(at)!=null)
                                throw new IllegalStateException("Gate trim changed since scan "+at);
                        }
                    }
                    for(var entry:layout.trim.entrySet())for(var a:entry.getValue()){
                        var pt=a.at();var at=new BlockPos(pt.x(),y+a.heightAboveRoad(),pt.z());
                        if(l.setBlock(at,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))trimmed++;
                    }
                    layout.streets.keySet().forEach(k->chunks.put(k.toLong(),k));return false;
                }
                if(painted>0||trimmed>0)l.getServer().saveEverything(true,false,true);
                // Do not advance the automatic completion flag while any gate still needs a redesign.
                if(layout.route.fullNetwork())CapitalBuildPipeline.completed(l,CapitalBuildPipeline.Stage.VEHICLE_STREETS);
                LOG.info("GODONE_CARRIAGE_SAVED blocks={} gateTrimBlocks={} geometryOnly=true allGates={}",painted,trimmed,layout.route.fullNetwork());
                return true;
            }
            var c=chunks.firstEntry().getValue();
            if(ticket==null){ticket=c;l.getChunkSource().addRegionTicket(TICKET,c,0,c.toLong());}
            var chunk=l.getChunkSource().getChunkNow(c.x,c.z);
            if(chunk==null){if(++wait>600)throw new IllegalStateException("City parcel did not load");return false;}
            wait=0;
            if(layout==null){
                for(int u=0;u<16;u++)for(int v=0;v<16;v++){
                    int x=c.getMinBlockX()+u,z=c.getMinBlockZ()+v;
                    if(!g.ward().contains(x+.5,y+1,z+.5))continue;
                    var at=new BlockPos(x,y,z);var pt=new Point(x,z);
                    int f=price(chunk,at);if(f!=0){survey.put(pt,f);continue;}
                    boolean aux=false;for(var gate:CapitalAuxiliaryGates.gates(l))
                        if(Math.abs(gate.x()-x)<=7&&Math.abs(gate.z()-z)<=7){aux=true;break;}
                    int f0=floor(chunk,at);
                    if(!aux||f0==0)continue;
                    var raw=new ArrayList<String>(4);
                    for(int j=1;j<=4;j++){
                        var upper=at.above(j);
                        var block=chunk.getBlockState(upper);
                        if(chunk.getBlockEntity(upper)!=null||!g.baseline().blocks().containsKey(upper))break;
                        raw.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block.getBlock()).getPath());
                    }
                    if(raw.equals(JAMB))columns.put(pt,new CapitalGateThroatSelector.Column(f0,raw,false));
                }
            }else for(var entry:layout.streets.get(c).entrySet()){
                var pt=entry.getKey();var at=new BlockPos(pt.x(),y,pt.z());
                if(price(chunk,at)!=0&&!preservedDeck(chunk.getBlockState(at))&&l.setBlock(at,entry.getValue(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))painted++;
            }
            chunks.pollFirstEntry();drop();return false;
        }
    }
}
