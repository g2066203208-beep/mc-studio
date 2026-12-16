package dev.realwalkers.territory;

import java.util.*;
import java.util.function.*;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** Non-destructive assigned-city builder. Survey and reserve access in memory; physical erection precedes paving. */
@EventBusSubscriber(modid="realwalkers")
public final class ProfiledCityConstruction {
    private static final Map<MinecraftServer,Run> ACTIVE=new IdentityHashMap<>();
    private static final TicketType<Long> TICKET=TicketType.create("godone_profiled_city",Long::compareTo);
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private ProfiledCityConstruction(){}
    public interface Kit {
        VillageCapitalBlueprints.Blueprint building(Lot lot,long seed);
        default VillageCapitalBlueprints.Blueprint large(Lot lot,long seed){return null;}
    }
    private static final class History extends SavedData {
        static final Factory<History> FACTORY=new Factory<>(History::new,History::load,null);
        final Map<Cell,Place> completed=new TreeMap<>();
        boolean paths;
        static History load(CompoundTag t,HolderLookup.Provider p){
            var h=new History();var a=t.getIntArray("Lots");
            for(int i=0;i+2<a.length;i+=3)if(a[i+2]>=0&&a[i+2]<Place.values().length)h.completed.put(new Cell(a[i],a[i+1]),Place.values()[a[i+2]]);
            h.paths=t.getBoolean("Paths");return h;
        }
        public CompoundTag save(CompoundTag t,HolderLookup.Provider p){
            var a=new int[completed.size()*3];int i=0;
            for(var e:completed.entrySet()){a[i++]=e.getKey().x();a[i++]=e.getKey().z();a[i++]=e.getValue().ordinal();}
            t.putIntArray("Lots",a);t.putBoolean("Paths",paths);return t;
        }
    }
    public static int start(ServerLevel l,CityProfileBinding binding,Collection<VillageCapitalWalls.Gate> existingPortals,
                            Set<Cell> certifiedInterior,Kit kit){
        if(!l.getServer().isSameThread()||ACTIVE.containsKey(l.getServer())||existingPortals.isEmpty())return 0;
        var claim=TerritoryHundredRuntime.claims(l.getServer()).stream().filter(c->binding.claimId().equals(c.id())).findFirst().orElse(null);
        if(claim==null||certifiedInterior.isEmpty()||certifiedInterior.size()>640)return 0;
        var history=l.getDataStorage().computeIfAbsent(History.FACTORY,"godone_profiled_city_"+binding.claimId());
        if(history.paths)return 0;
        int y=l.getChunkSource().getGenerator().getBaseHeight(claim.centerX(),claim.centerZ(),Heightmap.Types.WORLD_SURFACE_WG,l,l.getChunkSource().randomState())-1;
        var bounds=CapitalWard.calculate(claim,y+1,y,y+34,l.getMinBuildHeight(),l.getMaxBuildHeight());
        var r=new Run(l,binding,claim,bounds,kit,history,List.copyOf(existingPortals),List.copyOf(certifiedInterior),y);
        ACTIVE.put(l.getServer(),r);LOG.info("GODONE_PROFILED_CITY_SURVEY claim={} size={} floor={}",claim.id(),certifiedInterior.size(),y);
        return certifiedInterior.size();
    }
    public static boolean running(MinecraftServer s){return ACTIVE.containsKey(s);}
    public static int savedBuildings(ServerLevel l,String id){
        return l.getDataStorage().computeIfAbsent(History.FACTORY,"godone_profiled_city_"+id).completed.size();
    }
    public static Map<Cell,Place> savedPlots(ServerLevel l,String id){
        if(!l.getServer().isSameThread()||id==null||!id.matches("[a-z0-9_-]{1,48}"))return Map.of();
        return Map.copyOf(l.getDataStorage().computeIfAbsent(History.FACTORY,"godone_profiled_city_"+id).completed);
    }
    static void recordAdditionalPlot(ServerLevel l,String id,Cell cell,Place role){
        if(!l.getServer().isSameThread())throw new IllegalStateException("server thread only");
        var data=l.getDataStorage().computeIfAbsent(History.FACTORY,"godone_profiled_city_"+id);
        if(!data.paths||data.completed.putIfAbsent(cell,role)!=null)throw new IllegalStateException("unavailable industrial parcel");
        data.setDirty();
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var r=ACTIVE.get(e.getServer());if(r==null)return;
        try{if(r.tick()){r.drop();ACTIVE.remove(e.getServer());}}
        catch(Exception ex){LOG.error("GODONE_PROFILED_CITY_STOP",ex);r.drop();ACTIVE.remove(e.getServer());}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){var r=ACTIVE.remove(e.getServer());if(r!=null)r.drop();}
    private static boolean floor(BlockState s){
        return s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.STONE_BRICKS)||s.is(Blocks.POLISHED_ANDESITE)||
            s.is(Blocks.PACKED_MUD)||s.is(Blocks.COARSE_DIRT)||s.is(Blocks.ROOTED_DIRT)||s.is(Blocks.GRAVEL)||
            s.is(Blocks.DIRT_PATH)||s.is(Blocks.BRICKS)||s.is(Blocks.COBBLESTONE)||s.is(Blocks.SMOOTH_STONE)||
            s.is(Blocks.DEEPSLATE_BRICKS)||s.is(Blocks.POLISHED_DEEPSLATE)||s.is(Blocks.ANDESITE);
    }
    private static boolean originalRoad(BlockState s){
        return s.is(Blocks.PACKED_MUD)||s.is(Blocks.COARSE_DIRT)||s.is(Blocks.ROOTED_DIRT)||s.is(Blocks.STONE_BRICKS)||
            s.is(Blocks.BRICKS)||s.is(Blocks.DIRT_PATH)||s.is(Blocks.COBBLESTONE);
    }
    private record Build(Lot lot,VillageCapitalBlueprints.Blueprint form,Set<Cell> parcels){}
    private record Edit(BlockPos where,BlockState old,BlockState next){}
    private static final class Run {
        final ServerLevel l;final CityProfileBinding theme;final TerritoryHundredPlan.Claim claim;final CapitalWard.Volume bounds;
        final Kit kit;final History hist;final List<VillageCapitalWalls.Gate> portals;final List<Cell> scan;
        final Set<Cell> interior;final int y;final Cell hub;final Map<Cell,Survey> surveyed=new TreeMap<>();
        final Set<ChunkPos> held=new HashSet<>();final Map<String,BlockState> cache=new HashMap<>();
        final Set<Cell> reserves=new TreeSet<>();final Set<Cell> routes=new TreeSet<>();final Map<Cell,Road> paving=new TreeMap<>();
        List<Build> buildings;List<Road> roads;int i,j,k,wait,placed,blocked,wideBuilt,roadBlocks;
        Run(ServerLevel l,CityProfileBinding t,TerritoryHundredPlan.Claim c,CapitalWard.Volume b,Kit kit,History h,
            List<VillageCapitalWalls.Gate> a,List<Cell> land,int y){
            this.l=l;theme=t;claim=c;bounds=b;this.kit=kit;hist=h;portals=a;scan=land.stream().sorted().toList();
            interior=Set.copyOf(scan);this.y=y;hub=new Cell(c.centerX()>>4,c.centerZ()>>4);
        }
        void drop(){for(var c:held)l.getChunkSource().removeRegionTicket(TICKET,c,0,c.toLong());held.clear();}
        boolean loaded(Collection<Cell> places){
            boolean have=true;
            for(var p:places){
                var c=new ChunkPos(p.x(),p.z());
                if(held.add(c))l.getChunkSource().addRegionTicket(TICKET,c,0,c.toLong());
                if(l.getChunkSource().getChunkNow(c.x,c.z)==null)have=false;
            }
            if(!have&&++wait>450)throw new IllegalStateException("survey timed out");
            if(have)wait=0;return have;
        }
        LevelChunk chunk(Cell p){return l.getChunkSource().getChunkNow(p.x(),p.z());}
        boolean tick()throws Exception{
            if(i<scan.size()){
                var p=scan.get(i);if(!loaded(List.of(p)))return false;
                surveyed.put(p,read(p));i++;drop();return false;
            }
            if(buildings==null){prepare();return false;}
            if(j<buildings.size()){
                var b=buildings.get(j);
                if(!loaded(b.parcels))return false;
                if(erect(b)){
                    var role=b.lot.place();
                    for(var c:b.parcels)hist.completed.put(c,role);
                    hist.setDirty();placed++;if(b.parcels.size()>1)wideBuilt++;
                }else blocked++;
                j++;drop();
                if(j%28==0){
                    l.getServer().saveEverything(true,false,true);
                    LOG.info("GODONE_PROFILED_CITY_BUILD_PROGRESS claim={} attempted={} built={} blocked={}",claim.id(),j,placed,blocked);
                }
                return false;
            }
            if(roads==null){
                l.getServer().saveEverything(true,false,true);
                LOG.info("GODONE_PROFILED_CITY_BUILDINGS_SAVED claim={} physicalBuildings={} large={} occupiedParcels={} blocked={}",
                    claim.id(),placed,wideBuilt,hist.completed.size(),blocked);
                roads=new ArrayList<>(paving.values());
                return false;
            }
            if(k<roads.size()){
                var p=roads.get(k);if(!loaded(List.of(p.cell())))return false;
                pave(p);k++;drop();return false;
            }
            l.getServer().saveEverything(true,false,true);hist.paths=true;hist.setDirty();l.getDataStorage().save();
            LOG.info("GODONE_PROFILED_CITY_ROADS_SAVED claim={} blocks={} networkParcels={} buildingFirst=true",
                claim.id(),roadBlocks,roads.size());
            CityIndustrialInfill.start(l,theme,interior,y,Set.copyOf(reserves));
            return true;
        }
        Survey read(Cell c){
            var n=chunk(c);boolean occupied=false;int old=0;
            var sides=EnumSet.allOf(Side.class);
            int bx=c.x()*16,bz=c.z()*16;
            for(int u=0;u<16;u++)for(int v=0;v<16;v++){
                var p=new BlockPos(bx+u,y,bz+v);var base=n.getBlockState(p);
                if(!floor(base)||!base.getFluidState().isEmpty()||n.getBlockEntity(p)!=null)occupied=true;
                if(originalRoad(base)&&(u>=5&&u<=10||v>=5&&v<=10))old++;
                if(n.getHeight(Heightmap.Types.WORLD_SURFACE,u,v)>y)occupied=true;
            }
            if(occupied||hist.completed.containsKey(c))return new Survey(c,Use.PROTECTED,y,Set.of());
            return new Survey(c,c.equals(hub)?Use.PLAZA:old>=22?Use.OLD_STREET:Use.VACANT,y,sides);
        }
        void prepare(){
            var gates=new ArrayList<Gate>();
            for(var p:portals){
                int dx=p.alongX()?0:Integer.signum(claim.centerX()-p.x());
                int dz=p.alongX()?Integer.signum(claim.centerZ()-p.z()):0;
                for(int dist=4;dist<=44;dist++){
                    var c=new Cell((p.x()+dx*dist)>>4,(p.z()+dz*dist)>>4);
                    var row=surveyed.get(c);if(row==null||row.use()==Use.PROTECTED)continue;
                    if(row.use()!=Use.PLAZA)surveyed.put(c,new Survey(c,Use.OLD_STREET,y,row.ports()));
                    gates.add(new Gate(p.x()+":"+p.z(),c));break;
                }
            }
            var plan=theme.plan(l.getSeed(),claim,surveyed.values(),hub,gates,interior::contains,null);
            reserves.add(hub);
            reserves.addAll(plan.keptOpen());
            for(var side:Side.values())reserves.add(hub.move(side));
            if(plan.status()!=Status.READY&&plan.status()!=Status.UNDER_COVERAGE)
                throw new IllegalStateException("no usable common plan "+plan.status()+" gates="+gates);
            paving.putAll(plan.roads());routes.addAll(paving.keySet());
            var group=new ArrayList<Build>();var used=new HashSet<Cell>();
            var place=new ArrayList<>(plan.lots().values());place.sort(Comparator.<Lot>comparingInt(a->a.place()==Place.WORKSHOP?0:
                a.place()==Place.WAREHOUSE?1:a.place()==Place.HOUSING?3:2).thenComparing(Lot::cell));
            for(var a:place){
                var c=a.cell();if(used.contains(c)||a.place()==Place.FARM||a.place()==Place.PUBLIC_COURT)continue;
                long seed=CapitalOrganicStreets.noise(l.getSeed(),c);
                var big=kit.large(a,seed);
                if(big!=null){
                    var want=new LinkedHashSet<Cell>();boolean fit=true;
                    for(int x=0;x<(big.width()+15)/16;x++)for(int z=0;z<(big.depth()+15)/16;z++){
                        var q=new Cell(c.x()+x,c.z()+z);var row=surveyed.get(q);var original=plan.lots().get(q);
                        if(row==null||row.use()!=Use.VACANT||routes.contains(q)||used.contains(q)||
                            original!=null&&original.place()!=Place.WORKSHOP&&original.place()!=Place.HOUSING)fit=false;
                        want.add(q);
                    }
                    if(fit&&allDoors(big,c)){used.addAll(want);group.add(new Build(a,big,Set.copyOf(want)));continue;}
                }
                var f=kit.building(a,seed);
                if(f!=null&&f.width()<=16&&f.depth()<=16&&allDoors(f,c)){
                    used.add(c);group.add(new Build(a,f,Set.of(c)));
                }
            }
            buildings=List.copyOf(group);
            LOG.info("GODONE_PROFILED_CITY_PLAN claim={} candidates={} factoryPlots={} roadChunks={} status={} buildThenPave=true",
                claim.id(),buildings.size(),buildings.stream().filter(q->q.lot.place()==Place.WORKSHOP).count(),paving.size(),plan.status());
        }
        boolean allDoors(VillageCapitalBlueprints.Blueprint b,Cell c){
            if(b.entrances().isEmpty())return false;
            for(var e:b.entrances()){
                var side=Side.valueOf(e.facing().name());
                var p=e.approach();var outside=new Cell(c.x()+p.x()/16,c.z()+p.z()/16).move(side);
                if(!routes.contains(outside))return false;
            }
            return true;
        }
        boolean erect(Build b)throws Exception{
            var a=b.lot.cell();var changes=new ArrayList<Edit>();
            for(var cell:b.form.cells()){
                var r=cell.pos();var at=new BlockPos(a.x()*16+r.x(),y+r.y(),a.z()*16+r.z());
                if(!bounds.contains(at.getX()+.5,at.getY()+.5,at.getZ()+.5)||
                   !b.parcels.contains(new Cell(at.getX()>>4,at.getZ()>>4))||l.getBlockEntity(at)!=null)return false;
                var before=l.getBlockState(at);var next=cache.get(cell.blockState());
                if(next==null){next=BlockStateParser.parseForBlock(l.registryAccess().lookupOrThrow(Registries.BLOCK),cell.blockState(),false).blockState();cache.put(cell.blockState(),next);}
                if(before.equals(next))continue;
                if(r.y()==0?!floor(before)||originalRoad(before):!before.isAir())return false;
                changes.add(new Edit(at,before,next));
            }
            var done=new ArrayList<Edit>();
            try{for(var c:changes){
                if(!l.getBlockState(c.where).equals(c.old)||!l.setBlock(c.where,c.next,FLAGS))throw new IllegalStateException("blocked building "+c.where);
                done.add(c);
            }}catch(RuntimeException ex){for(var c:done.reversed())l.setBlock(c.where,c.old,FLAGS);return false;}
            return !changes.isEmpty();
        }
        void pave(Road r){
            if(hist.completed.containsKey(r.cell()))return;
            var b=r.cell();int half=r.clearWidth()/2;
            for(int x=0;x<16;x++)for(int z=0;z<16;z++){
                boolean in=Math.abs(x-8)<=half&&(z>=8?r.joins().contains(Side.SOUTH):r.joins().contains(Side.NORTH))||
                           Math.abs(z-8)<=half&&(x>=8?r.joins().contains(Side.EAST):r.joins().contains(Side.WEST))||
                           Math.abs(x-8)<=half&&Math.abs(z-8)<=half;
                if(!in&&!b.equals(hub))continue;
                var p=new BlockPos(b.x()*16+x,y,b.z()*16+z);var old=l.getBlockState(p);
                if(!floor(old)||originalRoad(old)||!l.isEmptyBlock(p.above())||!l.isEmptyBlock(p.above(2)))continue;
                var material=b.equals(hub)?Blocks.POLISHED_ANDESITE:half>=4?Blocks.STONE_BRICKS:Blocks.COBBLESTONE;
                if(l.setBlock(p,material.defaultBlockState(),FLAGS))roadBlocks++;
            }
        }
    }
}
