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
    private static final int STARTER_ROOMS=4;
    static boolean enabled(ServerLevel l){
        return l.dimension()==Level.OVERWORLD
          &&l.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator
          &&GodoneOriginRuntime.choice(l.getServer()).isPresent();
    }
    private static GodoneNaturalRealms data(ServerLevel l){return l.getDataStorage().computeIfAbsent(FACTORY,KEY);}
    static String patron(String realm){
        if(!realm.matches("realm_[0-9]{3}"))return "";
        int pos=Integer.parseInt(realm.substring(6))-1;
        var gods=GodoneOrigin.catalogue();
        return pos>=0&&pos<gods.size()?gods.get(pos).id():"";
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
        var map=SettlementMap.get(l);if(!map.atlasClaims().isEmpty())return;
        var c=new ChunkPos(l.getSharedSpawnPos());var occupied=map.occupiedChunksForPlanning();
        var claims=TerritoryHundredPlan.make(l.getSeed(),c.x-15,c.z-15,occupied::contains);
        if(map.installTerritoryHundred(claims))LOG.info("GODONE_NATURAL_REALMS_REGISTERED count={} terrain={}",claims.size(),l.getChunkSource().getGenerator().getClass().getSimpleName());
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
        if(!realm.equals("realm_001")){cx=a.centerX();cz=a.centerZ();}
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
            if(d.bedrooms.getOrDefault(t.id(),new ArrayList<>()).isEmpty())d.build(l,t.id(),18,true);
            return;
        }
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();if(s.getTickCount()%35!=0||s.getPlayerList().getPlayers().isEmpty())return;
        var l=s.overworld();if(!enabled(l))return;
        var d=data(l);var claims=SettlementMap.get(l).atlasClaims();
        if(claims.isEmpty())return;
        var player=s.getPlayerList().getPlayers().getFirst();var p=player.blockPosition();
        // First finish the player's district; never keep distant borders loaded just to build.
        var own=SettlementMap.get(l).settlementAt(new ChunkPos(p)).orElse("");
        var faith=GodoneOriginRuntime.choice(s).orElse(null);
        if(faith!=null&&faith.kind()==GodoneOrigin.Kind.EXISTING&&homes(l,faith.faction()).isEmpty()){
            prepareBirth(l,faith.faction());return;
        }
        if(!own.isEmpty())d.build(l,own,3,false);
        var next=claims.get(Math.floorMod(d.round++,claims.size()));
        if(Math.abs((p.getX()>>4)-next.centerX())<=21&&Math.abs((p.getZ()>>4)-next.centerZ())<=21)
            d.build(l,next.id(),3,false);
    }
    private static GodoneNaturalRealms load(CompoundTag t,HolderLookup.Provider p){
        var d=new GodoneNaturalRealms();
        for(var item:t.getList("Plans",Tag.TAG_COMPOUND)){
            var row=(CompoundTag)item;var name=row.getString("Town");var beds=new ArrayList<BlockPos>();
            for(long pos:row.getLongArray("Beds"))beds.add(BlockPos.of(pos));
            d.bedrooms.put(name,beds);d.cursors.put(name,row.getInt("Cursor"));
        }return d;
    }
    @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider p){
        var out=new ListTag();
        bedrooms.forEach((name,beds)->{var row=new CompoundTag();row.putString("Town",name);row.putInt("Cursor",cursors.getOrDefault(name,0));row.putLongArray("Beds",beds.stream().mapToLong(BlockPos::asLong).toArray());out.add(row);});
        t.put("Plans",out);return t;
    }
}
