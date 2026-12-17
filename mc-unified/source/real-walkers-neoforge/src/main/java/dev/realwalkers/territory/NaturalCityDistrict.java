package dev.realwalkers.territory;

import dev.realwalkers.GodoneNaturalRealms;
import dev.realwalkers.SettlementMap;
import java.util.*;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static dev.realwalkers.territory.VillageCapitalInteriorPlan.*;

/** Terrain adapter for the original capital planner and its original full-size modules. */
@EventBusSubscriber(modid="realwalkers")
public final class NaturalCityDistrict {
    private static final TicketType<Long> TICKET=TicketType.create("godone_natural_city",Long::compare);
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private static final Map<MinecraftServer,Job> RUNS=new IdentityHashMap<>();
    private static final Set<String> DRY=Set.of("grass_block","dirt","coarse_dirt","rooted_dirt","podzol","mycelium",
        "sand","red_sand","gravel","stone","andesite","granite","diorite","dirt_path","packed_mud","snow_block","clay");
    private static final class Index extends SavedData {
        private static final Factory<Index> FACTORY=new Factory<>(Index::new,Index::load,null);
        final Set<String> completed=new HashSet<>();
        final Map<String,String> stats=new LinkedHashMap<>();
        final Map<String,BlockPos> hubs=new LinkedHashMap<>();
        final Map<String,Long> retry=new HashMap<>();
        static Index load(CompoundTag t,HolderLookup.Provider p){
            var d=new Index();for(var n:t.getList("Finished",Tag.TAG_STRING))d.completed.add(n.getAsString());
            var hubs=t.getCompound("Hubs");for(var key:hubs.getAllKeys())d.hubs.put(key,BlockPos.of(hubs.getLong(key)));
            var s=t.getCompound("Stats");for(var key:s.getAllKeys())d.stats.put(key,s.getString(key));return d;
        }
        @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider p){
            var a=new ListTag();completed.stream().sorted().forEach(s->a.add(StringTag.valueOf(s)));t.put("Finished",a);
            var b=new CompoundTag();stats.forEach(b::putString);t.put("Stats",b);var h=new CompoundTag();hubs.forEach((key,pos)->h.putLong(key,pos.asLong()));t.put("Hubs",h);return t;
        }
    }
    private static Index data(ServerLevel l){return l.getDataStorage().computeIfAbsent(Index.FACTORY,"godone_natural_city_districts");}
    public static String result(ServerLevel l,String realm){return data(l).stats.getOrDefault(realm,"");}
    public static BlockPos builtHub(ServerLevel l,String realm){return data(l).hubs.get(realm);}
    private static boolean dry(BlockState s){
        return s.getFluidState().isEmpty()&&DRY.contains(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath())
            &&net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("minecraft");
    }
    private static boolean loose(BlockState s){
        return s.isAir()||s.is(Blocks.SNOW)||s.is(BlockTags.LEAVES)||s.is(Blocks.SHORT_GRASS)||s.is(Blocks.TALL_GRASS)
            ||s.is(Blocks.FERN)||s.is(Blocks.LARGE_FERN)||s.is(BlockTags.FLOWERS);
    }
    /** Find the soil, not the top of snow, leaves, an ice sheet or a roof. */
    private static BlockPos ground(ServerLevel l,int x,int z){
        if(l.getChunkSource().getChunkNow(x>>4,z>>4)==null)return null;
        int start=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
        for(int y=start;y>=start-2;y--){
            var p=new BlockPos(x,y,z);var b=l.getBlockState(p);
            if(loose(b)&&b.getFluidState().isEmpty())continue;
            if(!dry(b)||!b.isFaceSturdy(l,p,Direction.UP))return null;
            var a=l.getBlockState(p.above());var c=l.getBlockState(p.above(2));
            return loose(a)&&a.getFluidState().isEmpty()&&loose(c)&&c.getFluidState().isEmpty()?p:null;
        }
        return null;
    }
    private record Tile(Cell cell,int floor,int range,int points){}
    private record Edit(BlockPos p,BlockState old,BlockState next){}
    private static final class Job{
        final ServerLevel l;final String town;final long seed;final Cell target;final List<Cell> scan;
        final Map<Cell,Tile> tested=new TreeMap<>();final Set<Cell> onRoad=new HashSet<>(),used=new HashSet<>();
        final Map<String,BlockState> states=new HashMap<>();final EnumMap<Place,Integer> placed=new EnumMap<>(Place.class);
        final Set<ChunkPos> held=new HashSet<>();
        List<Road> roads;List<Lot> lots;Cell hub;int i,j,k,wait,roadBlocks;String status="SURVEY";
        Job(ServerLevel l,TerritoryHundredPlan.Claim claim,BlockPos anchor){
            this.l=l;town=claim.id();seed=l.getSeed()^((long)town.hashCode()*0x9E3779B97F4A7C15L);
            target=new Cell(anchor.getX()>>4,anchor.getZ()>>4);
            var region=new ArrayList<Cell>();
            for(int x=target.x()-6;x<=target.x()+6;x++)for(int z=target.z()-6;z<=target.z()+6;z++)
                if(claim.owns(x,z))region.add(new Cell(x,z));
            region.sort(Comparator.<Cell>comparingInt(c->dist(c,target)).thenComparing(Comparator.naturalOrder()));scan=List.copyOf(region);
        }
        void clear(){
            for(var p:held)l.getChunkSource().removeRegionTicket(TICKET,p,0,p.toLong());
            held.clear();wait=0;
        }
        boolean acquire(Collection<Cell> cells){
            boolean ok=true;
            for(var q:cells){
                var c=new ChunkPos(q.x(),q.z());if(held.add(c))l.getChunkSource().addRegionTicket(TICKET,c,0,c.toLong());
                ok&=l.getChunkSource().getChunkNow(c.x,c.z)!=null;
            }
            if(!ok)wait++;return ok;
        }
        boolean step() throws Exception {
            if(i<scan.size()){
                int until=Math.min(scan.size(),i+6);
                for(;i<until;i++){
                    var c=scan.get(i);
                    var n=l.getChunkSource().getChunkNow(c.x(),c.z());
                    if(n==null||!n.getBlockEntities().isEmpty())continue;
                    var heights=new ArrayList<Integer>();
                    for(int x=2;x<16;x+=4)for(int z=2;z<16;z+=4){
                        var g=ground(l,c.x()*16+x,c.z()*16+z);if(g!=null)heights.add(g.getY());}
                    if(heights.size()>=10){Collections.sort(heights);int range=heights.getLast()-heights.getFirst();
                        if(range<=5)tested.put(c,new Tile(c,heights.get(heights.size()/2),range,heights.size()));
                    }
                }
                if(i>=scan.size())LOG.info("GODONE_NATURAL_CITY_SURVEY town={} candidates={} dry={}",town,scan.size(),tested.size());
                return false;
            }
            if(roads==null){if(!plan())return true;return false;}
            if(j<roads.size()){
                var road=roads.get(j);
                if(!acquire(List.of(road.cell()))){if(wait>160){j++;clear();}return false;}
                int n=pave(road);if(n>=9){roadBlocks+=n;onRoad.add(road.cell());}
                j++;clear();return false;
            }
            if(k<lots.size()){
                var lot=lots.get(k);var field=form(lot);var usedParcels=footprint(lot.cell(),field);
                if(field==null||usedParcels.isEmpty()||!onRoad.contains(lot.cell().move(lot.facing()))){k++;return false;}
                if(!acquire(usedParcels)){if(wait>160){k++;clear();}return false;}
                if(erect(lot,field,usedParcels)){
                    used.addAll(usedParcels);placed.merge(lot.place(),1,Integer::sum);
                    LOG.info("GODONE_NATURAL_CITY_LANDMARK town={} role={} at={} {}",town,lot.place(),lot.cell().x(),lot.cell().z());
                }
                k++;clear();return false;
            }
            status="CHECKED";return true;
        }
        boolean plan(){
            if(tested.size()<20){status="INSUFFICIENT_DRY_LAND";return false;}
            var options=tested.values().stream().filter(a->a.points>=14&&a.range<=3)
                .sorted(Comparator.<Tile>comparingInt(a->a.range*4+dist(a.cell,target)).thenComparing(Tile::cell)).limit(12).toList();
            Plan best=null;Cell bestHub=null;int points=-1;
            for(var h:options){
                var reach=reachable(h.cell);
                if(reach.size()<17)continue;
                var rim=reach.stream().filter(c->dist(c,h.cell)>=3)
                    .sorted(Comparator.<Cell>comparingInt(c->-dist(c,h.cell)).thenComparing(Comparator.naturalOrder())).limit(2).toList();
                if(rim.isEmpty())continue;
                var surveyed=new ArrayList<Survey>();
                for(var c:reach){
                    var sides=EnumSet.noneOf(Side.class);
                    for(var side:Side.values())if(reach.contains(c.move(side))&&seam(c,side))sides.add(side);
                    surveyed.add(new Survey(c,c.equals(h.cell)?Use.PLAZA:rim.contains(c)?Use.OLD_STREET:Use.VACANT,0,sides));
                }
                var approaches=new ArrayList<Gate>();for(int n=0;n<rim.size();n++)approaches.add(new Gate("terrain-approach-"+n,rim.get(n)));
                var profile=new GodoneCityProfile.Layout(11,5,250,720,150,1,1,true);
                var p=VillageCapitalInteriorPlan.plan(seed,surveyed,h.cell,approaches,reach::contains,null,profile);
                int utility=p.lots().size()+3*(int)p.lots().values().stream().map(Lot::place).distinct().count();
                if(utility>points){points=utility;best=p;bestHub=h.cell;}
            }
            if(best==null||best.lots().isEmpty()){status="NO_CONNECTED_CITY_SITE";return false;}
            hub=bestHub;
            roads=best.roads().values().stream().sorted(Comparator.<Road>comparingInt(q->dist(q.cell(),hub)).thenComparing(Road::cell)).toList();
            final Set<Cell> roadCells=best.roads().keySet();
            lots=best.lots().values().stream().filter(a->a.place()!=Place.PUBLIC_COURT)
                .filter(a->roadCells.contains(a.cell().move(a.facing())))
                .sorted(Comparator.<Lot>comparingInt(x->priority(x.place())).thenComparingInt(x->dist(x.cell(),hub))).toList();
            LOG.info("GODONE_NATURAL_CITY_PLAN town={} survey={} roadCells={} originalPlannerLots={} status={}",town,tested.size(),roads.size(),lots.size(),best.status());
            return true;
        }
        Set<Cell> reachable(Cell start){
            var found=new TreeSet<Cell>();var visit=new ArrayDeque<Cell>();found.add(start);visit.add(start);
            while(!visit.isEmpty()){var c=visit.remove();for(var s:Side.values())if(seam(c,s)&&found.add(c.move(s)))visit.add(c.move(s));}return found;
        }
        boolean seam(Cell c,Side s){
            var a=tested.get(c);var b=tested.get(c.move(s));
            return a!=null&&b!=null&&Math.abs(a.floor-b.floor)<=2;
        }
        private int pave(Road road){
            var c=road.cell();int half=road.clearWidth()/2;
            var surface=new TreeMap<Integer,BlockPos>();
            for(int x=0;x<16;x++)for(int z=0;z<16;z++){
                boolean use=Math.abs(x-8)<=half&&(z>=8?road.joins().contains(Side.SOUTH):road.joins().contains(Side.NORTH))
                        ||Math.abs(z-8)<=half&&(x>=8?road.joins().contains(Side.EAST):road.joins().contains(Side.WEST))
                        ||Math.abs(z-8)<=half&&Math.abs(x-8)<=half;
                if(c.equals(hub)&&x>=1&&x<=14&&z>=1&&z<=14)use=true;
                if(use){var a=ground(l,c.x()*16+x,c.z()*16+z);if(a!=null)surface.put(x+16*z,a);}
            }
            var origin=surface.get(8+16*8);if(origin==null)return 0;
            var reachable=new HashSet<Integer>();var todo=new ArrayDeque<Integer>();reachable.add(136);todo.add(136);
            while(!todo.isEmpty()){
                int n=todo.remove();var pos=surface.get(n);
                for(int other:new int[]{n+1,n-1,n+16,n-16}){
                    var o=surface.get(other);
                    if(o!=null&&Math.abs(pos.getX()-o.getX())+Math.abs(pos.getZ()-o.getZ())==1
                        &&Math.abs(pos.getY()-o.getY())<=1&&reachable.add(other))todo.add(other);
                }
            }
            var material=c.equals(hub)?Blocks.POLISHED_ANDESITE:half>=4?Blocks.STONE_BRICKS:Blocks.COBBLESTONE;
            int done=0;
            for(int key:reachable){var pos=surface.get(key);
                if(l.setBlock(pos,material.defaultBlockState(),FLAGS))done++;
                var snow=l.getBlockState(pos.above());if(snow.is(Blocks.SNOW))l.setBlock(pos.above(),Blocks.AIR.defaultBlockState(),FLAGS);}
            return done;
        }
        private VillageCapitalBlueprints.Blueprint form(Lot lot){
            final var f=VillageCapitalBlueprints.Facing.valueOf(lot.facing().name());
            if(GodoneNaturalRealms.patron(town).equals("mechanical")){
                if(lot.place()==Place.WORKSHOP)return CapitalMechanicalKit.largeFactory(f,seed^lot.cell().hashCode());
                if(lot.place()==Place.WAREHOUSE||lot.place()==Place.HOUSING)return CapitalMechanicalKit.build(
                    lot.place()==Place.HOUSING?CapitalMechanicalKit.Kind.HOUSING:CapitalMechanicalKit.Kind.WAREHOUSE,f,seed^lot.cell().hashCode());
            }
            return VillageCapitalBlueprints.build(switch(lot.place()){
                case HOUSING->VillageCapitalBlueprints.Type.HOUSE;
                case SHOPHOUSE->VillageCapitalBlueprints.Type.SHOP;
                case PUBLIC_COURT->VillageCapitalBlueprints.Type.SHRINE;
                default->VillageCapitalBlueprints.Type.valueOf(lot.place().name());
            },f);
        }
        Set<Cell> footprint(Cell c,VillageCapitalBlueprints.Blueprint shape){
            if(shape==null)return Set.of();
            var cells=new LinkedHashSet<Cell>();
            for(int x=0;x<(shape.width()+15)/16;x++)for(int z=0;z<(shape.depth()+15)/16;z++){
                var p=new Cell(c.x()+x,c.z()+z);if(!tested.containsKey(p)||used.contains(p)||onRoad.contains(p))return Set.of();
                cells.add(p);
            }return cells;
        }
        private boolean erect(Lot lot,VillageCapitalBlueprints.Blueprint form,Set<Cell> parcels)throws Exception{
            var c=lot.cell();var plan=new LinkedHashMap<BlockPos,Edit>();var tile=tested.get(c);
            var entrance=form.entrances().stream().findFirst().orElse(null);
            if(entrance==null)return false;
            int dx=c.x()*16,dz=c.z()*16;
            var front=entrance.approach();var near=ground(l,dx+front.x(),dz+front.z());
            if(near==null)return false;
            int base=near.getY();
            if(Math.abs(base-tile.floor)>3)return false;
            var owner=SettlementMap.get(l);
            for(var v:form.cells()){
                var p=v.pos();var at=new BlockPos(dx+p.x(),base+p.y(),dz+p.z());
                if(!owner.settlementAt(new ChunkPos(at)).filter(town::equals).isPresent()||l.getBlockEntity(at)!=null)return false;
                var old=l.getBlockState(at);
                var target=states.get(v.blockState());
                if(target==null){target=BlockStateParser.parseForBlock(l.registryAccess().lookupOrThrow(Registries.BLOCK),v.blockState(),false).blockState();states.put(v.blockState(),target);}
                if(target.equals(old))continue;
                if(p.y()==0){
                    var soil=ground(l,at.getX(),at.getZ());
                    if(soil==null||Math.abs(soil.getY()-base)>2)return false;
                    if(soil.getY()<base)for(int y=soil.getY()+1;y<base;y++){var q=at.atY(y);var b=l.getBlockState(q);
                         if(!loose(b)||!b.getFluidState().isEmpty())return false;
                         plan.putIfAbsent(q,new Edit(q,b,Blocks.COBBLESTONE.defaultBlockState()));}
                    if(soil.getY()>base)for(int y=base+1;y<=soil.getY();y++){var q=at.atY(y);var b=l.getBlockState(q);
                         if(!dry(b)||l.getBlockEntity(q)!=null)return false;
                         plan.putIfAbsent(q,new Edit(q,b,Blocks.AIR.defaultBlockState()));}
                    if(!dry(old)&&!loose(old)||!old.getFluidState().isEmpty())return false;
                }else if(!plan.containsKey(at)&&(!loose(old)||!old.getFluidState().isEmpty()))return false;
                plan.put(at,new Edit(at,old,target));
            }
            var done=new ArrayList<Edit>();
            try{
                for(var e:plan.values()){
                    if(!l.getBlockState(e.p).equals(e.old)||!l.setBlock(e.p,e.next,FLAGS))throw new IllegalStateException("footprint conflict");
                    done.add(e);
                }
            }catch(RuntimeException issue){
                for(var e:done.reversed())l.setBlock(e.p,e.old,FLAGS);return false;
            }
            return !done.isEmpty();
        }
        String describe(){return "status="+status+" buildings="+placed.values().stream().mapToInt(Integer::intValue).sum()+" roles="+placed+" roadBlocks="+roadBlocks+" connectedRoadParcels="+onRoad.size();}
    }
    private static int dist(Cell a,Cell b){return Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z());}
    private static int priority(Place p){return switch(p){case MARKET,TOWN_HALL,SHOPHOUSE,WORKSHOP,INN->0;case SCHOOL,BATH,SHRINE,GUARDHOUSE,PRISON->1;case HOUSING->3;default->2;};}
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();var l=s.overworld();
        if(!GodoneNaturalRealms.enabled(l)||s.getPlayerList().getPlayers().isEmpty())return;
        var index=data(l);var job=RUNS.get(s);
        if(job==null){
            if(s.getTickCount()%40!=0)return;
            var p=s.getPlayerList().getPlayers().getFirst();var where=p.blockPosition();
            var town=dev.realwalkers.SettlementMap.get(l).settlementAt(new ChunkPos(where)).orElse("");
            if(!town.matches("realm_[0-9]{3}")||index.completed.contains(town)||index.retry.getOrDefault(town,0L)>l.getGameTime())return;
            var claim=TerritoryHundredRuntime.claims(s).stream().filter(c->c.id().equals(town)).findFirst().orElse(null);
            if(claim==null)return;
            job=new Job(l,claim,where);RUNS.put(s,job);LOG.info("GODONE_NATURAL_CITY_ENTER town={} anchor={}",town,where.toShortString());
        }
        try{if(!job.step())return;}
        catch(Exception ex){job.status="STOPPED";LOG.error("GODONE_NATURAL_CITY_STOP {}",job.town,ex);}
        job.clear();RUNS.remove(s);
        String proof=job.describe();
        if(!job.placed.isEmpty()&&!job.onRoad.isEmpty()){
            index.completed.add(job.town);
            if(job.hub!=null)index.hubs.put(job.town,l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                new BlockPos(job.hub.x()*16+8,0,job.hub.z()*16+8)));
        }else index.retry.put(job.town,l.getGameTime()+1200);
        index.stats.put(job.town,proof);index.setDirty();
        LOG.info("GODONE_NATURAL_CITY_RESULT town={} {}",job.town,proof);
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){var r=RUNS.remove(e.getServer());if(r!=null)r.clear();}
}
