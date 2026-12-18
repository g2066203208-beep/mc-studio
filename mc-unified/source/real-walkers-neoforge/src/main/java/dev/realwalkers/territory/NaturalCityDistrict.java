package dev.realwalkers.territory;

import dev.realwalkers.GodoneNaturalRealms;
import dev.realwalkers.CivicHallRegistry;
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
    private static final int SURVEY_REVISION=6;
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
        final Map<String,EnumMap<Place,Integer>> progress=new LinkedHashMap<>();
        final Map<String,Set<Long>> zones=new LinkedHashMap<>();
        final Map<String,Set<Long>> tried=new LinkedHashMap<>();
        final Map<String,Set<Long>> surveyedSectors=new LinkedHashMap<>();
        final Map<String,Set<Long>> builtSectors=new LinkedHashMap<>();
        final Set<String> resurvey=new LinkedHashSet<>();
        static Index load(CompoundTag t,HolderLookup.Provider p){
            var d=new Index();for(var n:t.getList("Finished",Tag.TAG_STRING))d.completed.add(n.getAsString());
            var hubs=t.getCompound("Hubs");for(var key:hubs.getAllKeys())d.hubs.put(key,BlockPos.of(hubs.getLong(key)));
            var s=t.getCompound("Stats");for(var key:s.getAllKeys())d.stats.put(key,s.getString(key));
            var zones=t.getCompound("Zones");for(var key:zones.getAllKeys()){var set=new LinkedHashSet<Long>();for(long x:zones.getLongArray(key))set.add(x);d.zones.put(key,set);}
            var attempts=t.getCompound("Attempted");for(var key:attempts.getAllKeys()){var set=new LinkedHashSet<Long>();for(long x:attempts.getLongArray(key))set.add(x);d.tried.put(key,set);}
            if(t.getInt("SurveyRevision")==SURVEY_REVISION){
                for(var n:t.getList("Resurvey",Tag.TAG_STRING))d.resurvey.add(n.getAsString());
            }else{
                d.tried.clear();d.resurvey.addAll(d.hubs.keySet());d.setDirty();
            }
            if(t.getInt("SurveyRevision")==SURVEY_REVISION)readSectors(t,"SurveyedSectors",d.surveyedSectors);
            readSectors(t,"BuiltSectors",d.builtSectors);
            d.hubs.forEach((town,pos)->d.zones.computeIfAbsent(town,k->new LinkedHashSet<>()).add(new ChunkPos(pos).toLong()));
            var pset=t.getCompound("Roles");for(var key:pset.getAllKeys()){
                var bucket=new EnumMap<Place,Integer>(Place.class);var row=pset.getCompound(key);
                for(var role:Place.values())if(row.getInt(role.name())>0)bucket.put(role,row.getInt(role.name()));
                d.progress.put(key,bucket);
            }
            // Migrate a truthful earlier physical-build report, not planned lots.
            for(var entry:d.stats.entrySet())if(!d.progress.containsKey(entry.getKey())){
                var summary=entry.getValue();int a=summary.indexOf("roles={"),b=a<0?-1:summary.indexOf('}',a);
                var bucket=new EnumMap<Place,Integer>(Place.class);
                if(b>a)for(String field:summary.substring(a+7,b).split(", ")){
                    var kv=field.split("=");if(kv.length!=2)continue;
                    try{int count=Integer.parseInt(kv[1]);if(count>0)bucket.put(Place.valueOf(kv[0]),count);}catch(IllegalArgumentException ignored){}
                }
                d.progress.put(entry.getKey(),bucket);
            }
            d.completed.clear(); // Completion must be re-verified across the regional network.
            return d;
        }
        private static void readSectors(CompoundTag t,String key,Map<String,Set<Long>> into){
            var tag=t.getCompound(key);for(var town:tag.getAllKeys()){
                var cells=new LinkedHashSet<Long>();for(long x:tag.getLongArray(town))cells.add(x);into.put(town,cells);
            }
        }
        private static void writeSectors(CompoundTag t,String key,Map<String,Set<Long>> from){
            var tag=new CompoundTag();from.forEach((town,cells)->tag.putLongArray(town,cells.stream().mapToLong(Long::longValue).toArray()));
            t.put(key,tag);
        }
        @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider p){
            t.putInt("SurveyRevision",SURVEY_REVISION);
            writeSectors(t,"SurveyedSectors",surveyedSectors);writeSectors(t,"BuiltSectors",builtSectors);
            var pending=new ListTag();resurvey.forEach(q->pending.add(StringTag.valueOf(q)));t.put("Resurvey",pending);
            var a=new ListTag();completed.stream().sorted().forEach(s->a.add(StringTag.valueOf(s)));t.put("Finished",a);
            var b=new CompoundTag();stats.forEach(b::putString);t.put("Stats",b);var h=new CompoundTag();hubs.forEach((key,pos)->h.putLong(key,pos.asLong()));t.put("Hubs",h);
            var roles=new CompoundTag();progress.forEach((town,items)->{
                var row=new CompoundTag();items.forEach((role,n)->row.putInt(role.name(),n));roles.put(town,row);
            });t.put("Roles",roles);
            var zs=new CompoundTag();zones.forEach((town,centers)->zs.putLongArray(town,centers.stream().mapToLong(Long::longValue).toArray()));t.put("Zones",zs);
            var attempts=new CompoundTag();tried.forEach((town,centers)->attempts.putLongArray(town,centers.stream().mapToLong(Long::longValue).toArray()));t.put("Attempted",attempts);return t;
        }
    }
    private static Index data(ServerLevel l){return l.getDataStorage().computeIfAbsent(Index.FACTORY,"godone_natural_city_districts");}
    public static String result(ServerLevel l,String realm){return data(l).stats.getOrDefault(realm,"");}
    public static boolean hasBuiltTownHall(ServerLevel l,String town){var roles=data(l).progress.get(town);return roles!=null&&roles.getOrDefault(Place.TOWN_HALL,0)>0;}
    public static BlockPos builtHub(ServerLevel l,String realm){return data(l).hubs.get(realm);}
    private static boolean dry(BlockState s){
        return s.getFluidState().isEmpty()&&DRY.contains(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath())
            &&net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals("minecraft");
    }
    private static boolean softEnoughToCut(BlockState s){
        return s.is(BlockTags.DIRT)||s.is(Blocks.SAND)||s.is(Blocks.RED_SAND)||s.is(Blocks.GRAVEL)||s.is(Blocks.SNOW_BLOCK)
            ||s.is(Blocks.CLAY);
    }
    private static boolean alreadyPaved(BlockState s){
        return s.is(Blocks.STONE_BRICKS)||s.is(Blocks.COBBLESTONE)||s.is(Blocks.POLISHED_ANDESITE);
    }
    private static boolean complete(Map<Place,Integer> existing){
        if(existing==null||existing.getOrDefault(Place.HOUSING,0)<60)return false;
        return EnumSet.of(Place.MARKET,Place.TOWN_HALL,Place.SHOPHOUSE,Place.WORKSHOP,Place.INN,Place.SCHOOL,Place.GUARDHOUSE,Place.WAREHOUSE)
            .stream().allMatch(role->existing.getOrDefault(role,0)>0);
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
            if((!dry(b)&&!alreadyPaved(b))||!b.isFaceSturdy(l,p,Direction.UP))return null;
            var a=l.getBlockState(p.above());var c=l.getBlockState(p.above(2));
            return loose(a)&&a.getFluidState().isEmpty()&&loose(c)&&c.getFluidState().isEmpty()?p:null;
        }
        return null;
    }
    private record Tile(Cell cell,int floor,int range,int points,int originalStreets){}
    private record Edit(BlockPos p,BlockState old,BlockState next){}
    private static final class Job{
        final ServerLevel l;final String town;final long seed;final Cell target;final List<Cell> scan;
        final Map<Cell,Tile> tested=new TreeMap<>();final Set<Cell> onRoad=new HashSet<>(),used=new HashSet<>(),protectedLots=new HashSet<>();
        final Map<String,BlockState> states=new HashMap<>();final EnumMap<Place,Integer> placed=new EnumMap<>(Place.class);
        final Set<ChunkPos> held=new HashSet<>();
        final EnumMap<Place,Integer> previous;
        final Map<String,Integer> housingRejections=new TreeMap<>();
        boolean supplemented;
        final boolean regional;
        boolean beforeLogin;
        int visited;
        List<Road> roads;List<Lot> lots;Cell hub;int i,j,k,wait,roadBlocks,wideRoadBlocks;String status="SURVEY";
        Job(ServerLevel l,TerritoryHundredPlan.Claim claim,BlockPos anchor,Map<Place,Integer> previous,boolean regional){
            this.l=l;town=claim.id();seed=l.getSeed()^((long)town.hashCode()*0x9E3779B97F4A7C15L);
            this.regional=regional;
            this.previous=new EnumMap<>(Place.class);this.previous.putAll(previous);
            target=new Cell(anchor.getX()>>4,anchor.getZ()>>4);
            var region=new ArrayList<Cell>();
            int extent=regional?4:6;
            for(int x=target.x()-extent;x<=target.x()+extent;x++)for(int z=target.z()-extent;z<=target.z()+extent;z++)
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
                if(beforeLogin && l.getChunkSource().getChunkNow(c.x,c.z)==null)
                    l.getChunk(c.x,c.z); // Main-server synchronous preparation; existing client ticks never take this path.
                ok&=l.getChunkSource().getChunkNow(c.x,c.z)!=null;
            }
            if(!ok)wait++;return ok;
        }
        boolean step() throws Exception {
            if(i<scan.size()){
                int until=Math.min(scan.size(),i+(regional?4:6));
                if(regional&&!acquire(scan.subList(i,until))&&wait<=80)return false;
                for(;i<until;i++){
                    var c=scan.get(i);
                    var n=l.getChunkSource().getChunkNow(c.x(),c.z());
                    if(n==null)continue;
                    visited++;
                    if(!n.getBlockEntities().isEmpty())protectedLots.add(c);
                    if(hasExistingStreet(c))onRoad.add(c);
                    var heights=new ArrayList<Integer>();int existingRoad=0;
                    for(int x=2;x<16;x+=4)for(int z=2;z<16;z+=4){
                        var g=ground(l,c.x()*16+x,c.z()*16+z);if(g!=null){heights.add(g.getY());if(alreadyPaved(l.getBlockState(g)))existingRoad++;}}
                    if(heights.size()>=10){Collections.sort(heights);int range=heights.getLast()-heights.getFirst();
                        if(range<=5)tested.put(c,new Tile(c,heights.get(heights.size()/2),range,heights.size(),existingRoad));
                    }
                }
                if(regional)clear();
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
                var lot=lots.get(k);
                int limit=lot.place()==Place.HOUSING?18:lot.place()==Place.SHOPHOUSE?8:lot.place()==Place.WORKSHOP?5:1;
                int already=placed.getOrDefault(lot.place(),0)+(lot.place()==Place.HOUSING?0:previous.getOrDefault(lot.place(),0));
                if(already>=limit){k++;return false;}
                if(lot.place()==Place.TOWN_HALL){
                    if(!onRoad.contains(lot.cell().move(lot.facing()))){k++;return false;}
                    var large=form(lot);
                    var compact=CivicHallDesign.compact(GodoneNaturalRealms.patron(town),VillageCapitalBlueprints.Facing.valueOf(lot.facing().name()));
                    for(var hall:List.of(large,compact)){
                        var area=footprint(lot.cell(),hall);
                        if(area.isEmpty())continue;
                        var access=new LinkedHashSet<>(area);access.add(lot.cell().move(lot.facing()));
                        if(!acquire(access)){if(wait<=160)return false;continue;}
                        if(!frontage(lot.cell(),lot.facing())||!erect(lot,hall,area))continue;
                        used.addAll(area);placed.merge(Place.TOWN_HALL,1,Integer::sum);
                        LOG.info("GODONE_NATURAL_CITY_LANDMARK town={} role=TOWN_HALL at={} {} form={}",town,lot.cell().x(),lot.cell().z(),hall==large?"full":"compact");
                        break;
                    }
                    k++;clear();return false;
                }
                var field=form(lot);var usedParcels=footprint(lot.cell(),field);
                if(field==null||usedParcels.isEmpty()||!onRoad.contains(lot.cell().move(lot.facing()))){k++;return false;}
                var access=new LinkedHashSet<>(usedParcels);
                if(regional||lot.place()==Place.HOUSING)access.add(lot.cell().move(lot.facing()));
                if(!acquire(access)){if(wait>160){k++;clear();}return false;}
                if(lot.place()==Place.HOUSING&&
                    Math.floorMod(seed^lot.cell().hashCode(),4L)==0&&
                    dev.realwalkers.PlayerLandRegistry.offer(l,town,new ChunkPos(lot.cell().x(),lot.cell().z()),
                        Direction.valueOf(lot.facing().name()))){
                    used.addAll(usedParcels);
                    LOG.info("GODONE_NATURAL_CITY_LAND_OFFER town={} cell={}",town,lot.cell());
                }else if((!regional||frontage(lot.cell(),lot.facing()))&&erect(lot,field,usedParcels)){
                    used.addAll(usedParcels);placed.merge(lot.place(),1,Integer::sum);
                    LOG.info("GODONE_NATURAL_CITY_LANDMARK town={} role={} at={} {}",town,lot.place(),lot.cell().x(),lot.cell().z());
                }
                k++;clear();return false;
            }
            if(!supplemented){
                supplemented=true;
                var extra=new ArrayList<Lot>();
                var need=List.of(Place.TOWN_HALL,Place.HOUSING,Place.SHOPHOUSE,Place.WORKSHOP,Place.INN,Place.SCHOOL,Place.GUARDHOUSE,Place.WAREHOUSE);
                var ordered=tested.keySet().stream().filter(c->!onRoad.contains(c)&&!used.contains(c)&&!protectedLots.contains(c))
                    .filter(c->Arrays.stream(Side.values()).anyMatch(x->likelyFrontage(c,x)))
                    .sorted(Comparator.<Cell>comparingInt(c->tested.get(c).range)
                        .thenComparingInt(c->dist(c,hub)).thenComparing(Comparator.naturalOrder())).limit(64).toList();
                for(var role:need)for(var c:ordered)for(var facing:Side.values())
                    if(likelyFrontage(c,facing))extra.add(new Lot(c,role,0,0,15,15,facing,8,8,3,2));
                if(!extra.isEmpty()){var more=new ArrayList<>(lots);more.addAll(extra);lots=List.copyOf(more);return false;}
            }
            if(!housingRejections.isEmpty())LOG.info("GODONE_NATURAL_CITY_HOUSING_REJECTIONS town={} reasons={}",town,housingRejections);
            status="CHECKED";return true;
        }
        boolean plan(){
            if(tested.size()<20)return extendExisting("INSUFFICIENT_DRY_LAND");
            var options=tested.values().stream().filter(a->a.points>=14&&a.range<=3)
                .sorted(Comparator.<Tile>comparingInt(a->a.range*4+dist(a.cell,target)).thenComparing(Tile::cell)).limit(12).toList();
            Plan best=null;Cell bestHub=null;int points=-1;
            for(var h:options){
                var reach=reachable(h.cell);
                if(reach.size()<17)continue;
                var rim=reach.stream().filter(c->dist(c,h.cell)>=3)
                    .sorted(Comparator.<Cell>comparingInt(c->-dist(c,h.cell)).thenComparing(Comparator.naturalOrder())).limit(2).toList();
                if(rim.isEmpty())continue;
                var prior=reach.stream().filter(c->tested.get(c).originalStreets>=4)
                    .min(Comparator.comparingInt(c->dist(c,h.cell))).orElse(null);
                if(prior!=null&&!prior.equals(h.cell)&&!rim.contains(prior)){
                    var withExisting=new ArrayList<>(rim);withExisting.add(prior);rim=List.copyOf(withExisting);
                }
                var surveyed=new ArrayList<Survey>();
                for(var c:reach){
                    var sides=EnumSet.noneOf(Side.class);
                    for(var side:Side.values())if(reach.contains(c.move(side))&&seam(c,side))sides.add(side);
                    surveyed.add(new Survey(c,c.equals(h.cell)?Use.PLAZA:rim.contains(c)||tested.get(c).originalStreets>=4?Use.OLD_STREET:Use.VACANT,0,sides));
                }
                var approaches=new ArrayList<Gate>();for(int n=0;n<rim.size();n++)approaches.add(new Gate("terrain-approach-"+n,rim.get(n)));
                var profile=new GodoneCityProfile.Layout(11,5,250,720,150,1,1,true);
                var p=VillageCapitalInteriorPlan.plan(seed,surveyed,h.cell,approaches,reach::contains,null,profile);
                int utility=p.lots().size()+3*(int)p.lots().values().stream().map(Lot::place).distinct().count();
                if(utility>points){points=utility;best=p;bestHub=h.cell;}
            }
            if(best==null||best.lots().isEmpty())return extendExisting("NO_CONNECTED_CITY_SITE");
            hub=bestHub;
            roads=best.roads().values().stream().sorted(Comparator.<Road>comparingInt(q->dist(q.cell(),hub)).thenComparing(Road::cell)).toList();
            final Set<Cell> roadCells=best.roads().keySet();
            lots=best.lots().values().stream().filter(a->a.place()!=Place.PUBLIC_COURT)
                .filter(a->roadCells.contains(a.cell().move(a.facing())))
                .sorted(Comparator.<Lot>comparingInt(x->priority(x.place())).thenComparingInt(x->dist(x.cell(),hub))).toList();
            LOG.info("GODONE_NATURAL_CITY_PLAN town={} survey={} roadCells={} originalPlannerLots={} status={}",town,tested.size(),roads.size(),lots.size(),best.status());
            return true;
        }
        boolean likelyFrontage(Cell c,Side side){
            return regional?onRoad.contains(c.move(side))&&seam(c,side):frontage(c,side);
        }
        boolean frontage(Cell c,Side side){
            var neighbor=c.move(side);
            if(!onRoad.contains(neighbor))return false;
            int dx=neighbor.x()-c.x(),dz=neighbor.z()-c.z();
            int x=c.x()*16+(dx<0?0:dx>0?15:8),z=c.z()*16+(dz<0?0:dz>0?15:8);
            for(int offset=-1;offset<=1;offset++){
                int px=x+offset*Math.abs(dz),pz=z+offset*Math.abs(dx);
                var approach=ground(l,px,pz);var street=ground(l,px+dx,pz+dz);
                if(approach!=null&&street!=null&&Math.abs(approach.getY()-street.getY())<=1
                    &&alreadyPaved(l.getBlockState(street)))return true;
            }
            return false;
        }
        boolean rejected(Lot lot,String reason){
            if(lot.place()==Place.HOUSING)housingRejections.merge(reason,1,Integer::sum);
            return false;
        }
        boolean extendExisting(String reason){
            var nearest=onRoad.stream().filter(c->tested.containsKey(c)).min(
                Comparator.<Cell>comparingInt(c->dist(c,target)).thenComparing(Comparator.naturalOrder()));
            if(nearest.isEmpty()){status=reason;return false;}
            hub=nearest.get();roads=List.of();lots=List.of();
            LOG.info("GODONE_NATURAL_CITY_INFILL town={} existingRoadParcels={} origin={}",town,onRoad.size(),hub);
            return true;
        }
        boolean hasExistingStreet(Cell c){
            int x=c.x()*16+8,z=c.z()*16+8;
            var middle=ground(l,x,z);
            if(middle==null||!alreadyPaved(l.getBlockState(middle)))return false;
            int joins=0;
            for(var side:Side.values()){
                var n=c.move(side);
                int dx=n.x()-c.x(),dz=n.z()-c.z();
                int length=dx+dz>0?7:8;
                var from=middle;
                for(int i=1;i<=length;i++){
                    var at=ground(l,x+dx*i,z+dz*i);
                    if(at==null||Math.abs(from.getY()-at.getY())>1||!alreadyPaved(l.getBlockState(at))){from=null;break;}
                    from=at;
                }
                if(from!=null)joins++;
            }
            return joins>=2;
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
            var c=road.cell();
            if(dev.realwalkers.PlayerLandRegistry.reservedForPlayers(l,new ChunkPos(c.x(),c.z())))return 0;
            if(road.clearWidth()>=NaturalRoadGrade.WIDTH&&!c.equals(hub)&&road.joins().size()==2&&
                ((road.joins().contains(Side.NORTH)&&road.joins().contains(Side.SOUTH))||
                 (road.joins().contains(Side.WEST)&&road.joins().contains(Side.EAST)))){
                int paved=gradeMain(road,road.joins().contains(Side.NORTH));
                if(paved>0){wideRoadBlocks+=paved;return paved;}
            }
            int half=Math.min(2,road.clearWidth()/2);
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
                if(alreadyPaved(l.getBlockState(pos))||l.setBlock(pos,material.defaultBlockState(),FLAGS))done++;
                var snow=l.getBlockState(pos.above());if(snow.is(Blocks.SNOW))l.setBlock(pos.above(),Blocks.AIR.defaultBlockState(),FLAGS);}
            return done;
        }
        private int gradeMain(Road road,boolean axisZ){
            var c=road.cell();
            var stations=new ArrayList<NaturalRoadGrade.Section>();
            var positions=new ArrayList<List<BlockPos>>();
            for(int u=0;u<16;u++){
                var row=new ArrayList<NaturalRoadGrade.Column>();
                var posRow=new ArrayList<BlockPos>();
                Integer pin=null;
                for(int v=-5;v<=5;v++){
                    var p=ground(l,c.x()*16+(axisZ?8+v:u),c.z()*16+(axisZ?u:8+v));
                    if(p==null)return 0;
                    var soil=l.getBlockState(p);boolean old=alreadyPaved(soil);
                    int cut=old?0:softEnoughToCut(soil)?2:0,fill=old?0:2;
                    row.add(new NaturalRoadGrade.Column(p.getY(),NaturalRoadGrade.Surface.DRY,cut,fill));posRow.add(p);
                    if(v==0&&(u==0||u==15)){
                        int step=u==0?-1:1;var neighbor=ground(l,p.getX()+(axisZ?0:step),p.getZ()+(axisZ?step:0));
                        if(neighbor!=null&&alreadyPaved(l.getBlockState(neighbor)))pin=neighbor.getY();
                    }
                }
                stations.add(new NaturalRoadGrade.Section(row,pin));positions.add(posRow);
            }
            var fit=NaturalRoadGrade.solve(stations);if(!fit.feasible())return 0;
            var edits=new LinkedHashMap<BlockPos,Edit>();
            for(int u=0;u<positions.size();u++){
                int y=fit.plan().floorAt(u);
                for(var p:positions.get(u)){
                    for(int yy=Math.min(y,p.getY());yy<=Math.max(y+3,p.getY()+1);yy++){
                        var q=p.atY(yy);var old=l.getBlockState(q);BlockState next;
                        if(yy>y){
                            if(!loose(old)&&!(yy<=p.getY()&&softEnoughToCut(old)))return 0;
                            next=Blocks.AIR.defaultBlockState();
                        }else if(yy==y){
                            if(!dry(old)&&!loose(old)&&!alreadyPaved(old))return 0;
                            next=Blocks.STONE_BRICKS.defaultBlockState();
                        }else{
                            if(yy==p.getY())continue;
                            if(!loose(old))return 0;
                            next=Blocks.COBBLESTONE.defaultBlockState();
                        }
                        if(!old.getFluidState().isEmpty()||l.getBlockEntity(q)!=null)return 0;
                        if(!old.equals(next))edits.put(q,new Edit(q,old,next));
                    }
                }
            }
            var placedNow=new ArrayList<Edit>();
            for(var edit:edits.values()){
                if(!l.getBlockState(edit.p).equals(edit.old)||!l.setBlock(edit.p,edit.next,FLAGS)){
                    for(var changed:placedNow.reversed())l.setBlock(changed.p,changed.old,FLAGS);
                    return 0;
                }
                placedNow.add(edit);
            }
            return 16*NaturalRoadGrade.WIDTH;
        }
        private VillageCapitalBlueprints.Blueprint form(Lot lot){
            final var f=VillageCapitalBlueprints.Facing.valueOf(lot.facing().name());
            if(lot.place()==Place.TOWN_HALL)return CivicHallDesign.plan(GodoneNaturalRealms.patron(town),f);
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
                var p=new Cell(c.x()+x,c.z()+z);if(!tested.containsKey(p)||used.contains(p)||onRoad.contains(p)||protectedLots.contains(p)||
                    dev.realwalkers.PlayerLandRegistry.reservedForPlayers(l,new ChunkPos(p.x(),p.z())))return Set.of();
                cells.add(p);
            }return cells;
        }
        private boolean erect(Lot lot,VillageCapitalBlueprints.Blueprint form,Set<Cell> parcels)throws Exception{
            var c=lot.cell();var tile=tested.get(c);
            var entrance=form.entrances().stream().findFirst().orElse(null);
            if(entrance==null)return false;
            if(lot.place()!=Place.HOUSING)return fit(lot,form,tile,entrance,c.x()*16,c.z()*16,false);
            var toStreet=c.move(lot.facing());
            int alongX=Math.abs(toStreet.z()-c.z()),alongZ=Math.abs(toStreet.x()-c.x());
            for(int delta:new int[]{0,1,-1,2,-2,3,-3}){
                int x=c.x()*16+delta*alongX,z=c.z()*16+delta*alongZ;
                boolean escapes=form.cells().stream().anyMatch(v->!v.blockState().equals("minecraft:air")&&
                    (((x+v.pos().x())>>4)!=c.x()||((z+v.pos().z())>>4)!=c.z()));
                if(escapes)continue;
                if(fit(lot,form,tile,entrance,x,z,true))return true;
            }
            return false;
        }
        private boolean fit(Lot lot,VillageCapitalBlueprints.Blueprint form,Tile tile,VillageCapitalBlueprints.Entrance entrance,
                            int dx,int dz,boolean house)throws Exception{
            var front=entrance.approach();var near=ground(l,dx+front.x(),dz+front.z());
            if(near==null)return rejected(lot,"blocked-entrance");
            int base=near.getY();
            boolean civic=lot.place()==Place.TOWN_HALL;
            BlockPos entranceStreet=null;
            if(house||civic){
                // Test the actual blueprint entrance, not just any walkable point on the parcel border.
                var c=lot.cell();var to=c.move(lot.facing());
                int stepX=to.x()-c.x(),stepZ=to.z()-c.z();
                for(var entry:form.entrances()){
                    var q=entry.approach();var walk=ground(l,dx+q.x(),dz+q.z());
                    if(walk==null)continue;
                    var edge=ground(l,walk.getX()+stepX,walk.getZ()+stepZ);
                    if(edge==null||!onRoad.contains(new Cell(edge.getX()>>4,edge.getZ()>>4))
                       ||!alreadyPaved(l.getBlockState(edge))||Math.abs(walk.getY()-edge.getY())>1
                       ||Math.abs(base-walk.getY())>1)continue;
                    entranceStreet=edge;break;
                }
                if(entranceStreet==null)return rejected(lot,"door-does-not-meet-street");
            }
            if(Math.abs(base-tile.floor)>4)return rejected(lot,"entrance-grade");
            var sample=new ArrayList<NaturalPlotEarthworks.Column>();
            var trunks=new LinkedHashMap<BlockPos,BlockState>();
            for(var entry:form.cells()){
                if(entry.pos().y()!=0)continue;
                int x=dx+entry.pos().x(),z=dz+entry.pos().z();var soil=ground(l,x,z);
                if(soil==null&&house)soil=spruceGround(x,z,trunks);
                if(soil==null){
                    int roof=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
                    var top=l.getBlockState(new BlockPos(x,roof,z));
                    return rejected(lot,"footprint-"+net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(top.getBlock()).getPath());
                }
                var layer=l.getBlockState(soil);
                sample.add(new NaturalPlotEarthworks.Column(x,z,soil.getY(),softEnoughToCut(layer),dry(layer),alreadyPaved(layer)));
            }
            var benches=NaturalPlotEarthworks.rank(sample,base,1,3,3);
            if(benches.isEmpty())return rejected(lot,"foundation-grade");
            for(var bench:benches){
                if(entranceStreet!=null&&Math.abs(entranceStreet.getY()-bench.gradeY())>1)continue;
                if(erectAt(form,dx,dz,bench.gradeY(),house?lot.cell():null,trunks)){
                    if(lot.place()==Place.TOWN_HALL&&CivicHallRegistry.bindBuilt(l,town,form,dx,bench.gradeY(),dz))
                        LOG.info("GODONE_CIVIC_HALL_READY town={} origin={},{},{}",town,dx,bench.gradeY(),dz);
                    LOG.info("GODONE_NATURAL_CITY_BENCH town={} grade={} cut={} fill={} doorStep={}",town,bench.gradeY(),bench.cut(),bench.fill(),Math.abs(base-bench.gradeY()));
                    return true;
                }
            }
            return rejected(lot,"building-envelope");
        }
        /** Treat only upright spruce with a matching natural canopy and rooted soil as clearable. */
        private BlockPos spruceGround(int x,int z,Map<BlockPos,BlockState> trunks){
            int top=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            var head=new BlockPos(x,top,z);var state=l.getBlockState(head);
            if(!state.is(Blocks.SPRUCE_LOG)||state.getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS)!=Direction.Axis.Y)return null;
            int length=0;
            while(length<18){
                var b=l.getBlockState(head.below(length));
                if(!b.is(Blocks.SPRUCE_LOG)||b.getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS)!=Direction.Axis.Y)break;
                length++;
            }
            if(length<4||length>=18)return null;
            var root=head.below(length);if(!l.getBlockState(root).is(BlockTags.DIRT))return null;
            int leaves=0;
            for(var d:Direction.Plane.HORIZONTAL){
                for(int dy=-2;dy<=1;dy++){
                    var q=head.relative(d).offset(0,dy,0);
                    if(l.getChunkSource().getChunkNow(q.getX()>>4,q.getZ()>>4)==null)return null;
                    var b=l.getBlockState(q);
                    if(b.is(Blocks.SPRUCE_LEAVES)&&!b.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT))leaves++;
                }
            }
            if(leaves<3)return null;
            for(int i=0;i<length;i++){var q=head.below(i);trunks.put(q,l.getBlockState(q));}
            return root;
        }
        private boolean erectAt(VillageCapitalBlueprints.Blueprint form,int dx,int dz,int base,Cell bounds,Map<BlockPos,BlockState> trunks)throws Exception{
            var plan=new LinkedHashMap<BlockPos,Edit>();
            trunks.forEach((q,b)->plan.put(q,new Edit(q,b,Blocks.AIR.defaultBlockState())));
            var owner=SettlementMap.get(l);
            for(var v:form.cells()){
                var p=v.pos();var at=new BlockPos(dx+p.x(),base+p.y(),dz+p.z());
                if(bounds!=null&&((at.getX()>>4)!=bounds.x()||(at.getZ()>>4)!=bounds.z())){
                    if(v.blockState().equals("minecraft:air"))continue;
                    return false;
                }
                if(!owner.settlementAt(new ChunkPos(at)).filter(town::equals).isPresent()||l.getBlockEntity(at)!=null)return false;
                var old=l.getBlockState(at);
                var target=states.get(v.blockState());
                if(target==null){target=BlockStateParser.parseForBlock(l.registryAccess().lookupOrThrow(Registries.BLOCK),v.blockState(),false).blockState();states.put(v.blockState(),target);}
                if(target.equals(old))continue;
                if(p.y()==0){
                    var soil=ground(l,at.getX(),at.getZ());
                    if(soil==null&&!trunks.isEmpty())soil=spruceGround(at.getX(),at.getZ(),new HashMap<>());
                    if(soil==null||alreadyPaved(l.getBlockState(soil))||Math.abs(soil.getY()-base)>3)return false;
                    if(soil.getY()<base)for(int y=soil.getY()+1;y<base;y++){var q=at.atY(y);var b=l.getBlockState(q);
                         if((!loose(b)&&!trunks.containsKey(q))||!b.getFluidState().isEmpty())return false;
                         plan.put(q,new Edit(q,b,Blocks.COBBLESTONE.defaultBlockState()));}
                    if(soil.getY()>base)for(int y=base+1;y<=soil.getY();y++){var q=at.atY(y);var b=l.getBlockState(q);
                         if(!softEnoughToCut(b)||l.getBlockEntity(q)!=null)return false;
                         plan.putIfAbsent(q,new Edit(q,b,Blocks.AIR.defaultBlockState()));}
                    if((!dry(old)&&!loose(old)&&!trunks.containsKey(at))||!old.getFluidState().isEmpty())return false;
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
        String describe(){return "status="+status+" buildings="+placed.values().stream().mapToInt(Integer::intValue).sum()+" roles="+placed+" roadBlocks="+roadBlocks+" road11="+wideRoadBlocks+" connectedRoadParcels="+onRoad.size();}
    }
    private static int dist(Cell a,Cell b){return Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z());}
    private static int priority(Place p){return switch(p){case TOWN_HALL->-1;case MARKET,SHOPHOUSE,WORKSHOP,INN->0;case SCHOOL,BATH,SHRINE,GUARDHOUSE,PRISON->1;case HOUSING->3;default->2;};}
    /** Find room for the next large district, away from finished cores but near land and the city already built. */
    private static BlockPos nextDistrict(ServerLevel l,TerritoryHundredPlan.Claim claim,BlockPos player,BlockPos existing,Set<Long> zones,Set<Long> tried){
        if(zones.isEmpty()&&tried.isEmpty())return existing==null?player:existing;
        var candidates=new ArrayList<BlockPos>();
        var pc=new ChunkPos(player);
        var table=new HashMap<Long,BlockPos>();
        int min=Math.max(claim.minX(),pc.x-9),max=Math.min(claim.maxX(),pc.x+9);
        int zi=Math.max(claim.minZ(),pc.z-9),za=Math.min(claim.maxZ(),pc.z+9);
        for(int x=min;x<=max;x++)for(int z=zi;z<=za;z++){
            if(!claim.owns(x,z)||l.getChunkSource().getChunkNow(x,z)==null)continue;
            var q=ground(l,x*16+8,z*16+8);if(q!=null)table.put(ChunkPos.asLong(x,z),q);
        }
        var quality=new HashMap<BlockPos,Integer>();
        for(int x=min;x<=max;x++)for(int z=zi;z<=za;z++){
            if(!claim.owns(x,z)||l.getChunkSource().getChunkNow(x,z)==null)continue;
            int separation=Integer.MAX_VALUE;
            for(long q:zones)separation=Math.min(separation,Math.abs(x-ChunkPos.getX(q))+Math.abs(z-ChunkPos.getZ(q)));
            if(!zones.isEmpty()&&(separation<5||separation>17))continue;
            boolean used=false;for(long q:tried)if(Math.abs(x-ChunkPos.getX(q))+Math.abs(z-ChunkPos.getZ(q))<=2){used=true;break;}
            if(used)continue;
            int bx=x*16+8,bz=z*16+8;var center=ground(l,bx,bz);if(center==null)continue;
            int good=0;for(int dz:new int[]{-7,0,7})for(int dx:new int[]{-7,0,7}){
                var g=ground(l,bx+dx,bz+dz);if(g!=null&&Math.abs(g.getY()-center.getY())<=2)good++;
            }
            if(good>=7){
                int neighbors=0;
                for(int iz=-2;iz<=2;iz++)for(int ix=-2;ix<=2;ix++){
                    var n=table.get(ChunkPos.asLong(x+ix,z+iz));if(n!=null&&Math.abs(n.getY()-center.getY())<=3)neighbors++;
                }
                if(neighbors>=12){var elevated=center.above();candidates.add(elevated);quality.put(elevated,neighbors);}
            }
        }
        candidates.sort(Comparator.<BlockPos>comparingInt(a->-quality.get(a)*12+(existing==null?a.distManhattan(player):a.distManhattan(existing)))
            .thenComparingLong(a->Long.rotateLeft(l.getSeed()^a.asLong(),27)));
        return candidates.isEmpty()?null:candidates.getFirst();
    }
    /** A fixed world-aligned sector ledger keeps world-scale work independent of the player's render distance. */
    private static List<Cell> sectors(TerritoryHundredPlan.Claim claim,BlockPos hub){
        var tiles=new HashMap<Cell,Integer>();
        for(int x=claim.minX();x<=claim.maxX();x++)for(int z=claim.minZ();z<=claim.maxZ();z++)
            if(claim.owns(x,z))tiles.merge(new Cell(Math.floorDiv(x,9)*9+4,Math.floorDiv(z,9)*9+4),1,Integer::sum);
        var center=new Cell(hub.getX()>>4,hub.getZ()>>4);
        return tiles.keySet().stream().filter(c->tiles.get(c)>=25)
            .sorted(Comparator.<Cell>comparingInt(c->dist(c,center))
                .thenComparingInt(c->-tiles.get(c)).thenComparing(Comparator.naturalOrder())).toList();
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();var l=s.overworld();
        if(!GodoneNaturalRealms.enabled(l)||s.getPlayerList().getPlayers().isEmpty())return;
        if(l.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator)return;
        var index=data(l);var job=RUNS.get(s);
        if(job==null){
            if(s.getTickCount()%40!=0)return;
            var p=s.getPlayerList().getPlayers().getFirst();var where=p.blockPosition();
            var town=dev.realwalkers.SettlementMap.get(l).settlementAt(new ChunkPos(where)).orElse("");
            if(!town.matches("realm_[0-9]{3}")||index.completed.contains(town)||index.retry.getOrDefault(town,0L)>l.getGameTime())return;
            var claim=TerritoryHundredRuntime.claims(s).stream().filter(c->c.id().equals(town)).findFirst().orElse(null);
            if(claim==null)return;
            var oldHub=index.hubs.get(town);
            var anchor=nextDistrict(l,claim,where,oldHub,index.zones.getOrDefault(town,Set.of()),index.tried.getOrDefault(town,Set.of()));
            if(oldHub!=null&&index.resurvey.contains(town)&&
                l.getChunkSource().getChunkNow(oldHub.getX()>>4,oldHub.getZ()>>4)!=null){
                anchor=oldHub;index.resurvey.remove(town);index.setDirty();
            }
            boolean regional=false;
            if(oldHub!=null&&(!index.tried.getOrDefault(town,Set.of()).isEmpty()||anchor==null)){
                var candidates=sectors(claim,oldHub);
                var checked=index.surveyedSectors.getOrDefault(town,Set.of());
                var next=candidates.stream().filter(c->!checked.contains(ChunkPos.asLong(c.x(),c.z()))).findFirst();
                if(next.isPresent()){
                    var c=next.get();anchor=new BlockPos(c.x()*16+8,oldHub.getY(),c.z()*16+8);regional=true;
                    LOG.info("GODONE_NATURAL_CITY_SECTOR town={} sector={} surveyed={}/{} territoryChunks={}",town,c,checked.size(),candidates.size(),claim.size());
                }
            }
            if(anchor==null){index.retry.put(town,l.getGameTime()+360);return;}
            job=new Job(l,claim,anchor,index.progress.getOrDefault(town,new EnumMap<>(Place.class)),regional);RUNS.put(s,job);
            LOG.info("GODONE_NATURAL_CITY_ENTER town={} anchor={} regional={}",town,anchor.toShortString(),regional);
        }
        try{if(!job.step())return;}
        catch(Exception ex){job.status="STOPPED";LOG.error("GODONE_NATURAL_CITY_STOP {}",job.town,ex);}
        job.clear();RUNS.remove(s);
        record(l,index,job);
    }
    private static void record(ServerLevel l,Index index,Job job){
        String proof=job.describe();
        var progress=index.progress.computeIfAbsent(job.town,k->new EnumMap<>(Place.class));job.placed.forEach((k,n)->progress.merge(k,n,Integer::sum));
        long sector=ChunkPos.asLong(job.target.x(),job.target.z());
        if(job.regional&&!job.beforeLogin&&job.visited*4>=job.scan.size()*3){
            index.surveyedSectors.computeIfAbsent(job.town,k->new LinkedHashSet<>()).add(sector);
            if(job.placed.getOrDefault(Place.HOUSING,0)>=4&&job.wideRoadBlocks>0)
                index.builtSectors.computeIfAbsent(job.town,k->new LinkedHashSet<>()).add(sector);
        }
        // Do not certify a complete city from one prosperous district or unused territory alone.
        index.retry.put(job.town,l.getGameTime()+(job.placed.isEmpty()?220:780));
        if(job.placed.isEmpty()&&!job.beforeLogin)index.tried.computeIfAbsent(job.town,k->new LinkedHashSet<>()).add(ChunkPos.asLong(job.target.x(),job.target.z()));
        if(!job.placed.isEmpty()&&!job.onRoad.isEmpty()){
            if(job.hub!=null)index.zones.computeIfAbsent(job.town,k->new LinkedHashSet<>()).add(ChunkPos.asLong(job.hub.x(),job.hub.z()));
            if(job.hub!=null)index.hubs.put(job.town,l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                new BlockPos(job.hub.x()*16+8,0,job.hub.z()*16+8)));
        }
        index.stats.put(job.town,proof+" cumulative="+progress);index.setDirty();
        LOG.info("GODONE_NATURAL_CITY_RESULT town={} {}",job.town,proof);
    }

    /**
     * Called only when the natural realm atlas is first installed, inside ServerStartedEvent.
     * Real roads and buildings use the same terrain/ownership checks as ordinary city growth.
     * Do not visit 100 claims, or keep five districts held in memory at once.
     */
    public static void prepareBeforeEntry(ServerLevel l,List<TerritoryHundredPlan.Claim> claims){
        if(!l.getServer().isSameThread()||!GodoneNaturalRealms.enabled(l))return;
        Index index=data(l);
        long deadline=System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(75);
        var existing=SettlementMap.get(l).atlasClaims();
        for(var proposed:claims){
            String town=proposed.id();
            if(GodoneNaturalRealms.patron(town).isBlank()||System.nanoTime()>=deadline)continue;
            var claim=existing.stream().filter(c->c.id().equals(town)).findFirst().orElse(null);
            if(claim==null||index.hubs.containsKey(town))continue;
            BlockPos anchor=entryAnchor(l,claim);
            if(anchor==null){LOG.info("GODONE_PRE_ENTRY_CITY town={} outcome=NO_DRY_APPROACH",town);continue;}
            var job=new Job(l,claim,anchor,index.progress.getOrDefault(town,new EnumMap<>(Place.class)),true);
            job.beforeLogin=true;
            var localDeadline=Math.min(deadline,System.nanoTime()+java.util.concurrent.TimeUnit.SECONDS.toNanos(14));
            boolean finished=false;
            try{
                for(int step=0;step<420&&System.nanoTime()<localDeadline;step++){
                    if(job.step()){finished=true;break;}
                    if(job.hub!=null&&job.wideRoadBlocks>=32&&job.placed.getOrDefault(Place.TOWN_HALL,0)>0&&
                        job.placed.getOrDefault(Place.HOUSING,0)>0){job.status="INITIAL_DISTRICT";break;}
                }
                if(!finished&&!job.status.equals("INITIAL_DISTRICT"))job.status="PRE_ENTRY_BUDGET";
            }catch(Exception issue){
                job.status="PRE_ENTRY_DEFERRED";
                LOG.warn("GODONE_PRE_ENTRY_CITY failed for {}",town,issue);
            }finally{job.clear();}
            record(l,index,job);
            boolean core=job.wideRoadBlocks>=32&&job.placed.getOrDefault(Place.TOWN_HALL,0)>0&&job.placed.getOrDefault(Place.HOUSING,0)>0;
            if(!core&&index.hubs.containsKey(town)){index.resurvey.add(town);index.setDirty();}
            LOG.info("GODONE_PRE_ENTRY_CITY town={} initialCore={} {}",town,core,job.describe());
        }
    }
    private static BlockPos entryAnchor(ServerLevel l,TerritoryHundredPlan.Claim claim){
        var generator=l.getChunkSource().getGenerator();
        var random=l.getChunkSource().randomState();
        var spawn=l.getSharedSpawnPos();
        int ox=claim.id().equals("realm_001")?spawn.getX()>>4:claim.centerX()>>4;
        int oz=claim.id().equals("realm_001")?spawn.getZ()>>4:claim.centerZ()>>4;
        ox=Math.max(claim.minX()+2,Math.min(claim.maxX()-2,ox));
        oz=Math.max(claim.minZ()+2,Math.min(claim.maxZ()-2,oz));
        BlockPos best=null;int smallest=Integer.MAX_VALUE;
        for(int x=ox-6;x<=ox+6;x+=2)for(int z=oz-6;z<=oz+6;z+=2){
            if(!claim.owns(x,z))continue;
            int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE,wet=0,owned=0;
            for(int dx=-2;dx<=2;dx+=2)for(int dz=-2;dz<=2;dz+=2){
                if(!claim.owns(x+dx,z+dz))continue;
                int bx=(x+dx)*16+8,bz=(z+dz)*16+8;owned++;
                int dry=generator.getBaseHeight(bx,bz,Heightmap.Types.OCEAN_FLOOR_WG,l,random);
                int top=generator.getBaseHeight(bx,bz,Heightmap.Types.WORLD_SURFACE_WG,l,random);
                if(top-dry>1||top<l.getSeaLevel()-1){wet++;continue;}
                low=Math.min(low,top);high=Math.max(high,top);
            }
            if(owned<8||wet>2||high==Integer.MIN_VALUE)continue;
            int score=(high-low)*10+wet*22+Math.abs(x-ox)+Math.abs(z-oz);
            if(score<smallest){smallest=score;best=new BlockPos(x*16+8,(low+high)/2,z*16+8);}
        }
        return best;
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){var r=RUNS.remove(e.getServer());if(r!=null)r.clear();}
}
