package dev.realwalkers;

import dev.realwalkers.territory.TerritoryHundredPlan;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** New natural saves only. Respect native ground and separate territory registration from actual building counts. */
@EventBusSubscriber(modid="realwalkers")
public final class GodoneNaturalRealms extends SavedData {
    private static final String KEY="godone_natural_realms_v1";
    private static final Factory<GodoneNaturalRealms> FACTORY=new Factory<>(GodoneNaturalRealms::new,GodoneNaturalRealms::load,null);
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private final Map<String,ArrayList<BlockPos>> bedrooms=new LinkedHashMap<>();
    private final Map<String,Integer> cursors=new HashMap<>();
    private int round;
    private static final int EDGE_REVISION=1;
    private final Set<String> shaped=new HashSet<>();
    private final Set<String> polished=new HashSet<>();
    private static final int STARTER_ROOMS=4;
    public static boolean enabled(ServerLevel l){
        return l.dimension()==Level.OVERWORLD
          &&l.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator
          &&(l.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator
              ||GodoneOriginRuntime.choice(l.getServer()).isPresent());
    }
    private static GodoneNaturalRealms data(ServerLevel l){return l.getDataStorage().computeIfAbsent(FACTORY,KEY);}
    public static String patron(String realm){
        if(!realm.matches("realm_[0-9]{3}"))return "";
        int pos=Integer.parseInt(realm.substring(6))-1;
        var gods=GodoneOrigin.catalogue();
        return pos>=0&&pos<gods.size()&&!"angel".equals(gods.get(pos).id())?gods.get(pos).id():"";
    }
    static Set<ChunkPos> homes(ServerLevel l,String patron){
        if(!enabled(l))return Set.of();
        var out=new HashSet<ChunkPos>();
        data(l).bedrooms.forEach((key,values)->{if(patron(key).equals(patron))for(var p:values)out.add(new ChunkPos(p));});
        return out;
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void start(ServerStartedEvent e){
        var l=e.getServer().overworld();if(!enabled(l))return;
        var map=SettlementMap.get(l);
        if(map.atlasClaims().size()==100)return;
        var c=new ChunkPos(l.getSharedSpawnPos());
        var nonRealm=new HashSet<Long>();
        var known=map.save(new CompoundTag(),l.registryAccess()).getCompound("Towns");
        for(var name:known.getAllKeys())if(!name.matches("realm_[0-9]{3}"))for(var pos:map.town(name))
            nonRealm.add(dev.realwalkers.territory.ChunkTerritoryIndex.key(pos.x,pos.z));
        var generator=l.getChunkSource().getGenerator();
        var cityFirst=generator instanceof dev.realwalkers.worldgen.CityFirstGenerator first?first:null;
        var claims=cityFirst==null?TerritoryHundredPlan.make(l.getSeed(),c.x-15,c.z-15,nonRealm::contains)
            :dev.realwalkers.worldgen.CityFirstGenerator.claims(l.getSeed());
        if(known.getAllKeys().stream().anyMatch(key->key.matches("realm_[0-9]{3}"))){
            var repaired=map.repairIncompleteNaturalRealms(claims);
            var d=data(l);d.polished.removeAll(repaired);d.setDirty();
            LOG.info("GODONE_NATURAL_REALMS_REINDEX repaired={} complete={}",repaired.size(),map.atlasClaims().size());
            return;
        }
        if(map.installTerritoryHundred(claims)){
            // Only new claims: settle the five playable surface nations before first login.
            // Existing maps keep their saved buildings and exact claim masks.
            var d=data(l);
            if(cityFirst==null){
                for(var site:claims)if(!patron(site.id()).isBlank())d.shape(l,site,true);
                dev.realwalkers.territory.NaturalCityDistrict.prepareBeforeEntry(l,claims);
            }else{
                // This preset already writes its city blocks during chunk generation.
                // Bring the primary city's nine-by-nine layout all the way to FULL before login.
                var spawn=cityFirst.primarySpawn(l.getSeed());
                var center=new ChunkPos(spawn);
                int radius=dev.realwalkers.worldgen.CityFirstLayout.RADIUS;
                l.setDefaultSpawnPos(spawn,0);
                for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++)
                    l.getChunk(center.x+dx,center.z+dz);
                LOG.info("GODONE_CITY_FIRST_READY primary={} fullCityChunks={}",spawn.toShortString(),(2*radius+1)*(2*radius+1));
            }
            l.getDataStorage().save();
            LOG.info("GODONE_NATURAL_REALMS_REGISTERED count={} fixed_surface_factions={} terrain={}",claims.size(),FactionTerritoryLocator.OVERWORLD.size(),l.getChunkSource().getGenerator().getClass().getSimpleName());
        }
        else LOG.warn("GODONE_NATURAL_REALMS_REGISTRATION_FAILED count={}",claims.size());
    }
    private static List<ChunkPos> lots(ServerLevel l,String realm){
        var map=SettlementMap.get(l);var parts=map.town(realm);
        if(parts.isEmpty())return List.of();
        var a=map.atlasClaims().stream().filter(c->c.id().equals(realm)).findFirst().orElse(null);
        if(a==null)return List.of();
        var origin=l.getSharedSpawnPos();
        int cx=Math.max(a.minX()+2,Math.min(a.maxX()-2,origin.getX()>>4));
        int cz=Math.max(a.minZ()+2,Math.min(a.maxZ()-2,origin.getZ()>>4));
        if(!realm.equals("realm_001")){cx=a.centerX()>>4;cz=a.centerZ()>>4;}
        final int bx=cx,bz=cz;
        return parts.stream().sorted(Comparator.<ChunkPos>comparingInt(c->Math.abs(c.x-bx)+Math.abs(c.z-bz))
            .thenComparingLong(ChunkPos::toLong)).toList();
    }
    private void build(ServerLevel l,String realm,int budget,boolean allowLoad){
        var tiles=lots(l,realm);if(tiles.isEmpty())return;
        var rooms=bedrooms.computeIfAbsent(realm,k->new ArrayList<>());
        if(rooms.size()>=STARTER_ROOMS)return;
        int cursor=cursors.getOrDefault(realm,0);
        var g=l.getChunkSource().getGenerator();var random=l.getChunkSource().randomState();
        for(int i=0;i<budget;i++){
            if(cursor>=tiles.size())break;
            var c=tiles.get(cursor++);cursors.put(realm,cursor);setDirty();
            if(l.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator first&&first.reserved(l.getSeed(),c))continue;
            var p=c.getMiddleBlockPosition(0);
            int solid=g.getBaseHeight(p.getX(),p.getZ(),Heightmap.Types.OCEAN_FLOOR_WG,l,random);
            int surface=g.getBaseHeight(p.getX(),p.getZ(),Heightmap.Types.WORLD_SURFACE_WG,l,random);
            if(surface-solid>1||surface<l.getSeaLevel()-1)continue;
            if(l.getChunkSource().getChunkNow(c.x,c.z)==null){
                if(!allowLoad){cursors.put(realm,cursor-1);return;}
                l.getChunk(c.x,c.z);
            }
            var bed=GodoneOriginFounding.buildNaturalRoom(l,c,realm,patron(realm),rooms.size());
            if(bed!=null){rooms.add(bed.immutable());setDirty();
                LOG.info("GODONE_NATURAL_HOME realm={} bed={} total={}",realm,bed.toShortString(),rooms.size());return;}
        }
    }
    static void prepareBirth(ServerLevel l,String faith){
        if(!enabled(l))return;
        var d=data(l);
        for(var t:SettlementMap.get(l).atlasClaims()){
            if(!patron(t.id()).equals(faith))continue;
            var rooms=d.bedrooms.computeIfAbsent(t.id(),key->new ArrayList<>());
            if(l.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator g
                    &&rooms.isEmpty()){
                for(var bed:g.homeBeds(l.getSeed(),t.id()).stream().limit(12).toList()){
                    var c=new ChunkPos(bed);l.getChunk(c.x,c.z);
                    if(GodoneOriginSpawn.verifiedHome(l,bed,t.id(),Set.of())!=null)rooms.add(bed);
                    if(rooms.size()>=STARTER_ROOMS)break;
                }
                if(!rooms.isEmpty())d.setDirty();
            }
            if(rooms.isEmpty())d.build(l,t.id(),18,true);
            return;
        }
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();if(s.getTickCount()%35!=0||s.getPlayerList().getPlayers().isEmpty())return;
        var l=s.overworld();if(!enabled(l))return;
        var d=data(l);var claims=SettlementMap.get(l).atlasClaims();
        if(claims.isEmpty())return;
        var player=s.getPlayerList().getPlayers().getFirst();var p=player.blockPosition();
        if(s.getTickCount()%140==0&&!(l.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator)){
            var toShape=claims.stream().filter(c->!d.polished.contains(c.id()))
                .min(Comparator.comparingLong(c->Math.abs((long)c.centerX()-p.getX())+Math.abs((long)c.centerZ()-p.getZ()))).orElse(null);
            if(toShape!=null)d.shape(l,toShape,false);
        }
        // First finish the player's district; never keep distant borders loaded just to build.
        var own=SettlementMap.get(l).settlementAt(new ChunkPos(p)).orElse("");
        var faith=GodoneOriginRuntime.choice(s).orElse(null);
        if(faith!=null&&faith.kind()==GodoneOrigin.Kind.EXISTING&&homes(l,faith.faction()).isEmpty()){
            prepareBirth(l,faith.faction());return;
        }
        if(!own.isEmpty())d.build(l,own,3,false);
        var next=claims.get(Math.floorMod(d.round++,claims.size()));
        if(Math.abs((p.getX()>>4)-(next.centerX()>>4))<=21&&Math.abs((p.getZ()>>4)-(next.centerZ()>>4))<=21)
            d.build(l,next.id(),3,false);
    }
    private void shape(ServerLevel l,TerritoryHundredPlan.Claim claim,boolean fresh){
        var map=SettlementMap.get(l);
        var guard=new HashSet<Long>();
        for(var p:bedrooms.getOrDefault(claim.id(),new ArrayList<>())){
            var c=new ChunkPos(p);
            for(int z=-1;z<=1;z++)for(int x=-1;x<=1;x++)if(claim.owns(c.x+x,c.z+z))guard.add(ChunkPos.asLong(c.x+x,c.z+z));
        }
        var g=l.getChunkSource().getGenerator();var rng=l.getChunkSource().randomState();
        var score=new HashMap<Long,Integer>();
        var occupied=map.occupiedChunksForPlanning();
        java.util.function.LongPredicate available=key->{
            var c=new ChunkPos(key);
            for(int z=-1;z<=1;z++)for(int x=-1;x<=1;x++)
                if(!claim.owns(c.x+x,c.z+z)&&occupied.contains(ChunkPos.asLong(c.x+x,c.z+z)))return false;
            return l.getWorldBorder().isWithinBounds(c);
        };
        var fit=fresh?dev.realwalkers.territory.TerrainClaimShape.fit(claim,l.getSeed(),guard,available,c->{
            // One survey sample per 3x3 chunk tile, plus an uphill difference.
            int x=Math.floorDiv(c.x,3)*48+24,z=Math.floorDiv(c.z,3)*48+24;
            return score.computeIfAbsent(ChunkPos.asLong(x,z),ignored->{
                int floor=g.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,l,rng);
                int high=g.getBaseHeight(x,z,Heightmap.Types.WORLD_SURFACE_WG,l,rng);
                int neighbor=g.getBaseHeight(x+19,z+19,Heightmap.Types.OCEAN_FLOOR_WG,l,rng);
                return high-floor>=2?18+Math.min(20,high-floor):Math.min(16,Math.abs(floor-neighbor)/2);
            });
        }):dev.realwalkers.territory.TerrainClaimShape.polishExisting(claim,available);
        int added=0;
        for(long k:fit)if(!claim.owns(ChunkPos.getX(k),ChunkPos.getZ(k)))added++;
        int removed=fit.isEmpty()?0:map.town(claim.id()).size()-fit.size()+added;
        if((added!=0||removed!=0)&&map.reshapeNaturalRealm(claim.id(),fit,fresh)){
            cursors.put(claim.id(),0);
            dev.realwalkers.territory.TerritoryHundredRuntime.refreshTerrain(l.getServer(),map.atlasClaims());
            LOG.info("GODONE_NATURAL_EDGE realm={} chunks={} added={} retained={} removed={} samples={}",
                claim.id(),fit.size(),added,fit.size()-added,removed,score.size());
        }
        shaped.add(claim.id());polished.add(claim.id());setDirty();
    }
    private static GodoneNaturalRealms load(CompoundTag t,HolderLookup.Provider p){
        var d=new GodoneNaturalRealms();
        for(var name:t.getList("Shaped",Tag.TAG_STRING))d.shaped.add(name.getAsString());
        if(t.getInt("EdgeRevision")==EDGE_REVISION)
            for(var name:t.getList("Polished",Tag.TAG_STRING))d.polished.add(name.getAsString());
        for(var item:t.getList("Plans",Tag.TAG_COMPOUND)){
            var row=(CompoundTag)item;var name=row.getString("Town");var beds=new ArrayList<BlockPos>();
            for(long pos:row.getLongArray("Beds"))beds.add(BlockPos.of(pos));
            d.bedrooms.put(name,beds);d.cursors.put(name,row.getInt("Cursor"));
        }return d;
    }
    @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider p){
        var out=new ListTag();
        bedrooms.forEach((name,beds)->{var row=new CompoundTag();row.putString("Town",name);row.putInt("Cursor",cursors.getOrDefault(name,0));row.putLongArray("Beds",beds.stream().mapToLong(BlockPos::asLong).toArray());out.add(row);});
        t.putInt("EdgeRevision",EDGE_REVISION);var polishedNames=new ListTag();
        polished.stream().sorted().forEach(name->polishedNames.add(StringTag.valueOf(name)));t.put("Polished",polishedNames);
        t.put("Plans",out);var done=new ListTag();shaped.stream().sorted().forEach(name->done.add(StringTag.valueOf(name)));t.put("Shaped",done);return t;
    }
}
