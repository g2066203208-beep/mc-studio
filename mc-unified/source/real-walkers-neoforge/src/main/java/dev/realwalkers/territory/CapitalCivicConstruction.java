package dev.realwalkers.territory;

import java.util.*;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.realwalkers.territory.CapitalCivicPlacementPlan.*;

@EventBusSubscriber(modid="realwalkers")
public final class CapitalCivicConstruction {
    private static final Map<MinecraftServer,Job> JOBS=new IdentityHashMap<>();
    private static final TicketType<Long> TICKET=TicketType.create("godone_civic_buildings",Long::compareTo);
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private CapitalCivicConstruction(){}
    static boolean running(MinecraftServer s){return JOBS.containsKey(s);}
    private static final class History extends SavedData{
        static final Factory<History> FACTORY=new Factory<>(History::new,History::load,null);
        final EnumMap<Use,Plot> sites=new EnumMap<>(Use.class);
        static History load(CompoundTag t,HolderLookup.Provider p){
            var h=new History();for(var use:Use.values()){
                int[] a=t.getIntArray(use.name());if(a.length==2)h.sites.put(use,new Plot(a[0],a[1]));
            }return h;
        }
        public CompoundTag save(CompoundTag t,HolderLookup.Provider p){
            sites.forEach((u,s)->t.putIntArray(u.name(),new int[]{s.x(),s.z()}));return t;
        }
    }
    public static Map<Use,Plot> saved(ServerLevel level){
        return Map.copyOf(level.getDataStorage().computeIfAbsent(History.FACTORY,"godone_capital_civic_landmarks").sites);
    }
    static int begin(ServerLevel l){
        if(!l.getServer().isSameThread()||running(l.getServer()))return 0;
        var g=CapitalInteriorSurvey.geometry(l).orElseThrow();
        var history=l.getDataStorage().computeIfAbsent(History.FACTORY,"godone_capital_civic_landmarks");
        var d=CapitalConstruction.surveyData(l);var rows=d.recover(g,l.getSeed());
        if(!d.complete||rows.isEmpty())return 0;
        var v1=CapitalInteriorSurvey.assemble(l,g,rows);
        var major=new HashSet<VillageCapitalInteriorPlan.Cell>();v1.plan().gatePaths().values().forEach(major::addAll);
        var palace=CapitalOrganicStreets.selectPalace(rows,g.plaza(),major);
        var city=VillageCapitalInteriorPlan.plan(l.getSeed(),rows.values(),g.plaza(),v1.gates(),g.interior()::contains,palace);
        var locked=new HashSet<VillageCapitalInteriorPlan.Cell>(palace.grounds());locked.add(g.plaza());
        var historic=new HashSet<VillageCapitalInteriorPlan.Cell>();
        VillageCapitalInteriorPlan.Cell farm=null;
        for(var s:CapitalDistrictLayout.sites(city,rows,palace,l.getSeed())){
            historic.addAll(s.parcels());
            if(s.place()==VillageCapitalInteriorPlan.Place.FARM)farm=s.anchor();
            if(s.place()==VillageCapitalInteriorPlan.Place.FARM||s.place()==VillageCapitalInteriorPlan.Place.BATH||
                s.place()==VillageCapitalInteriorPlan.Place.PUBLIC_COURT)locked.addAll(s.parcels());
        }
        for(var s:CapitalGardenCourts.plan(rows,city,historic,g.plaza(),farm,l.getSeed()))locked.add(s.land());
        for(var s:rows.values())if(s.use()==VillageCapitalInteriorPlan.Use.PROTECTED)locked.add(s.cell());
        var gates=new ArrayList<>(g.baseline().gates());gates.addAll(CapitalAuxiliaryGates.gates(l));
        var street=new HashSet<Plot>();street.add(plot(g.plaza()));
        for(var road:city.roads().values()){
            var cell=road.cell();int neighbors=0;
            for(var f:VillageCapitalInteriorPlan.Side.values())if(city.roads().containsKey(cell.move(f)))neighbors++;
            if(neighbors>1||major.contains(cell))street.add(plot(cell));
        }
        var candidate=new ArrayList<Plot>();
        for(var c:g.interior()){
            var p=plot(c);
            if(locked.contains(c)||street.contains(p)||history.sites.containsValue(p))continue;
            boolean gateLane=gates.stream().anyMatch(k->
                k.alongX()?Math.abs(c.x()-(k.x()>>4))<=1&&Math.abs(c.z()-(k.z()>>4))<=4:
                            Math.abs(c.z()-(k.z()>>4))<=1&&Math.abs(c.x()-(k.x()>>4))<=4);
            if(gateLane)continue;
            candidate.add(p);
        }
        candidate.sort(Comparator.comparingInt((Plot p)->Math.abs(p.x()-g.plaza().x())+Math.abs(p.z()-g.plaza().z()))
            .thenComparingInt(Plot::x).thenComparingInt(Plot::z));
        JOBS.put(l.getServer(),new Job(l,g,history,candidate,street));
        return candidate.size();
    }
    private static Plot plot(VillageCapitalInteriorPlan.Cell p){return new Plot(p.x(),p.z());}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var j=JOBS.get(e.getServer());if(j==null)return;
        try{if(j.tick()){j.drop();JOBS.remove(e.getServer());}}
        catch(Exception ex){j.drop();JOBS.remove(e.getServer());LOG.error("GODONE_CIVIC_BUILD_STOP",ex);}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){var j=JOBS.remove(e.getServer());if(j!=null)j.drop();}
    private static boolean ground(BlockState s){
        return s.is(Blocks.STONE_BRICKS)||s.is(Blocks.POLISHED_ANDESITE)||s.is(Blocks.ANDESITE)||s.is(Blocks.BRICKS)
            ||s.is(Blocks.COBBLESTONE)||s.is(Blocks.SMOOTH_STONE)||s.is(Blocks.CRACKED_STONE_BRICKS)
            ||s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.GRAVEL);
    }
    private static final class Job {
        final ServerLevel l;final CapitalInteriorSurvey.Geometry g;final History history;
        final List<Plot> lots;final Set<Plot> street,open=new HashSet<>();
        final Set<ChunkPos> held=new HashSet<>();final Set<Long> walkable=new HashSet<>();final List<Plot> frontageSurvey;final int y;int i,wait,frontIndex;
        Iterator<Placement> placements;Placement current;
        Job(ServerLevel l,CapitalInteriorSurvey.Geometry g,History s,List<Plot> lots,Set<Plot> street){
            this.l=l;this.g=g;history=s;this.lots=lots;this.street=street;y=g.ward().core()-1;
            var nearby=new HashSet<Plot>();
            for(var lot:lots)for(var face:VillageCapitalBlueprints.Facing.values()){
                var p=lot.step(face);if(street.contains(p))nearby.add(p);
            }
            frontageSurvey=nearby.stream().sorted(Comparator.comparingInt(Plot::x).thenComparingInt(Plot::z)).toList();
        }
        void drop(){for(var c:held)l.getChunkSource().removeRegionTicket(TICKET,c,0,c.toLong());held.clear();}
        LevelChunk use(Plot p){
            var c=new ChunkPos(p.x(),p.z());
            if(held.add(c))l.getChunkSource().addRegionTicket(TICKET,c,0,c.toLong());
            return l.getChunkSource().getChunkNow(c.x,c.z);
        }
        boolean tick() throws Exception{
            if(i<lots.size()){
                var p=lots.get(i);var c=use(p);
                if(c==null){if(++wait>360)throw new IllegalStateException("Unloaded city parcel "+p);return false;}
                if(free(c))open.add(p);
                i++;wait=0;drop();return false;
            }
            if(frontIndex<frontageSurvey.size()){
                var p=frontageSurvey.get(frontIndex);var c=use(p);
                if(c==null){if(++wait>360)throw new IllegalStateException("Street did not load "+p);return false;}
                for(int u=0;u<16;u++)for(int v=0;v<16;v++){
                    var at=new BlockPos(p.x()*16+u,y+1,p.z()*16+v);
                    if(ground(c.getBlockState(at.below()))&&c.getBlockState(at).isAir()&&c.getBlockState(at.above()).isAir())
                        walkable.add(at.asLong());
                }
                frontIndex++;wait=0;drop();return false;
            }
            if(placements==null){
                var plan=choose(l.getSeed(),plot(g.plaza()),open,street,Set.of(),p->!history.sites.containsKey(p.use())&&frontClear(p));
                LOG.info("GODONE_CIVIC_SITING open={} selected={} missing={}",open.size(),
                    plan.placements().stream().map(p->p.use()+"@"+p.anchor()+"/"+p.face()).toList(),plan.pending());
                placements=plan.placements().iterator();
            }
            if(current==null){
                if(!placements.hasNext()){
                    if(history.sites.size()==Use.values().length)CapitalBuildPipeline.completed(l,CapitalBuildPipeline.Stage.CIVIC_LANDMARKS);
                    LOG.info("GODONE_CIVIC_LANDMARKS_SAVED {}",history.sites);return true;
                }
                current=placements.next();wait=0;
            }
            boolean ready=true;for(var p:current.footprint())if(use(p)==null)ready=false;
            for(var p:current.front())if(use(p)==null)ready=false;
            if(!ready){if(++wait>360)throw new IllegalStateException("Landmark lots not loaded");return false;}
            if(place(current)){
                history.sites.put(current.use(),current.anchor());history.setDirty();
                l.getServer().saveEverything(true,false,true);
                LOG.info("GODONE_CIVIC_LANDMARK_SAVED {} {} {}",current.use(),current.anchor(),current.face());
            }else LOG.info("GODONE_CIVIC_SKIPPED_UNSAFE {} {}",current.use(),current.anchor());
            current=null;drop();return false;
        }
        boolean free(LevelChunk c){
            int bx=c.getPos().getMinBlockX(),bz=c.getPos().getMinBlockZ();
            for(int u=0;u<16;u++)for(int v=0;v<16;v++){
                if(c.getHeight(Heightmap.Types.WORLD_SURFACE,u,v)>y)return false;
                var p=new BlockPos(bx+u,y,bz+v);
                if(!ground(c.getBlockState(p))||c.getBlockEntity(p)!=null)return false;
            }
            return true;
        }
        boolean frontClear(Placement p){
            for(var e:p.building().entrances()){
                var q=e.approach();
                var dir=net.minecraft.core.Direction.valueOf(e.facing().name());
                var at=new BlockPos(p.anchor().x()*16+q.x(),y+1,p.anchor().z()*16+q.z()).relative(dir);
                for(int i=0;i<3;i++)if(!walkable.contains(at.relative(dir,i).asLong()))return false;
            }
            return true;
        }
        boolean place(Placement p)throws Exception{
            for(var x:p.footprint())if(!free(use(x)))return false;
            int bx=p.anchor().x()*16,bz=p.anchor().z()*16;
            for(var e:p.building().entrances()){
                var edge=e.approach();
                var dir=net.minecraft.core.Direction.valueOf(e.facing().name());
                var mouth=new BlockPos(bx+edge.x(),y+1,bz+edge.z()).relative(dir);
                for(int i=0;i<3;i++){
                    var a=mouth.relative(dir,i);
                    if(!l.hasChunkAt(a)||!ground(l.getBlockState(a.below()))||!l.isEmptyBlock(a)||!l.isEmptyBlock(a.above()))return false;
                }
            }
            var parsed=new HashMap<String,BlockState>();
            var diff=new LinkedHashMap<BlockPos,BlockState>();
            for(var a:p.building().cells()){
                var k=a.pos();var at=new BlockPos(bx+k.x(),y+k.y(),bz+k.z());
                if(!g.ward().contains(at.getX()+.5,at.getY()+.5,at.getZ()+.5)||l.getBlockEntity(at)!=null)return false;
                var s=parsed.get(a.blockState());
                if(s==null){s=BlockStateParser.parseForBlock(l.registryAccess().lookupOrThrow(Registries.BLOCK),a.blockState(),false).blockState();parsed.put(a.blockState(),s);}
                if(at.getY()==y?!ground(l.getBlockState(at)):!l.isEmptyBlock(at))return false;
                diff.put(at,s);
            }
            var prior=new LinkedHashMap<BlockPos,BlockState>();
            try{
                for(var b:diff.entrySet()){
                    var at=b.getKey();var s=l.getBlockState(at);
                    if(b.getValue().equals(s))continue;
                    prior.put(at,s);
                    if(!l.setBlock(at,b.getValue(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE))
                        throw new IllegalStateException("Unable to place civic block "+at);
                }
            }catch(Exception ex){
                var undo=new ArrayList<>(prior.entrySet());Collections.reverse(undo);
                for(var a:undo)l.setBlock(a.getKey(),a.getValue(),Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE);
                throw ex;
            }
            return true;
        }
    }
}
