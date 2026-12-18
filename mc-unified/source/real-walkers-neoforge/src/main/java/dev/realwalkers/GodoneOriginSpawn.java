package dev.realwalkers;

import java.nio.file.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BedBlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** First arrival only, using world-owned origin + live claims. Legacy worlds have no marker and no side effects. */
@EventBusSubscriber(modid="realwalkers")
public final class GodoneOriginSpawn extends SavedData {
    private static final String STORAGE="godone_origin_spawn";
    private static final Factory<GodoneOriginSpawn> FACTORY=new Factory<>(GodoneOriginSpawn::new,GodoneOriginSpawn::load,null);
    private static final TicketType<Long> SEARCH=TicketType.create("godone_origin_probe",Long::compare);
    private static final Map<MinecraftServer,Probe> PROBES=new WeakHashMap<>();
    private static final TicketType<ChunkPos> DISTRICT=TicketType.create("godone_origin_district",Comparator.comparingLong(ChunkPos::toLong),150);
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    record Arrival(BlockPos spawn,BlockPos bed,String town) { boolean house(){return bed!=null;} }
    final Map<UUID,Arrival> arrivals=new LinkedHashMap<>();
    static final class Probe {
        ChunkPos ticket; long ticketAt, nextSearch, nextNotice; UUID owner; int scan;
        void release(ServerLevel l){if(ticket!=null){l.getChunkSource().removeRegionTicket(SEARCH,ticket,0,ticket.toLong());ticket=null;}}
        void load(ServerLevel l,ChunkPos chunk,long now){
            if(chunk.equals(ticket))return;
            release(l);ticket=chunk;ticketAt=now;l.getChunkSource().addRegionTicket(SEARCH,chunk,0,chunk.toLong());
        }
    }
    static ServerLevel arrivalLevel(MinecraftServer server,GodoneOrigin.Choice choice){
        return AngelOriginTutorial.angel(choice)?server.getLevel(angelgate.Gate.HEAVEN):server.overworld();
    }
    static GodoneOriginSpawn data(ServerLevel l){return l.getDataStorage().computeIfAbsent(FACTORY,STORAGE);}
    static boolean acceptsTown(String town,String country,String faction){
        return !faction.isBlank()&&(faction.equals(town)||faction.equals(country));
    }
    static String canonicalPatron(String town){
        // These two shipped capital identities have verified city profiles; do not infer the others by index.
        return switch(town){case "realm_001"->"villager";case "realm_002"->"mechanical";default->"";};
    }
    private static String country(ServerLevel l,SettlementMap map,String town){
        var explicit=map.nationSite(town).map(SettlementMap.NationSite::country).orElse("");
        return explicit.isBlank()?(GodoneNaturalRealms.enabled(l)?GodoneNaturalRealms.patron(town):canonicalPatron(town)):explicit;
    }
    static String settledFaction(MinecraftServer server,UUID player){
        var a=data(server.overworld()).arrivals.get(player);
        return a!=null&&(a.house()||a.town().equals("angel"))?a.town():"";
    }
    private static boolean ownVenue(GodoneOrigin.Choice c){
        return CivicOriginTutorial.custom(c)||c.background()==GodoneOrigin.Background.FARM;
    }
    private static Arrival districtAnchor(ServerLevel level,ChunkPos c){
        return SettlementMap.get(level).settlementAt(c)
            .map(t->new Arrival(c.getMiddleBlockPosition(level.getSeaLevel()),null,t)).orElse(null);
    }
    private static Optional<OriginDistricts.Site> backgroundSite(ServerLevel level,GodoneOrigin.Choice c,Arrival a){
        if(ownVenue(c)){
            var around=new ChunkPos(a.spawn);
            level.getChunkSource().addRegionTicket(DISTRICT,around,2,around);
        }
        return switch(c.background().name()){
            case "ORPHANAGE","SEWER","NOBLE" -> OriginDistricts.prepare(level,c,a.spawn,a.town);
            case "FARM","APPRENTICE","MERCHANT","GUARD","COURIER","HEALER","TRAVELER" -> TradeOriginSites.prepare(level,c,a.spawn,a.town);
            default -> Optional.empty();
        };
    }
    private static void civilianMembership(ServerPlayer p,Arrival a){
        if(!a.house())return;
        var data=p.getPersistentData();var saved=data.getCompound("PlayerPersisted");
        saved.putString("RealWalkersStartFaction",a.town());
        saved.putString("GodoneOriginRole","civilian");
        data.put("PlayerPersisted",saved);
    }

    private static boolean claimsAny(SettlementMap map,ChunkPos p){return map.settlementAt(p).isPresent();}
    static boolean wilderness(ServerLevel l,BlockPos at){
        var map=SettlementMap.get(l);var c=new ChunkPos(at);
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if(claimsAny(map,new ChunkPos(c.x+dx,c.z+dz)))return false;
        return true;
    }
    static boolean loaded(ServerLevel l,BlockPos p){return l.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)!=null;}
    static boolean underRoof(ServerLevel level,BlockPos p){
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING,p.getX(),p.getZ())>p.getY()+1;
    }
    static boolean safe(ServerLevel l,BlockPos p){
        if(!loaded(l,p)||l.isOutsideBuildHeight(p.above(2))||!l.getWorldBorder().isWithinBounds(p))return false;
        var ground=p.below();var s=l.getBlockState(ground);
        if(!s.isFaceSturdy(l,ground,Direction.UP)||!l.getFluidState(ground).isEmpty()||
          s.is(Blocks.MAGMA_BLOCK)||s.is(Blocks.CACTUS)||s.is(Blocks.CAMPFIRE)||s.is(Blocks.SOUL_CAMPFIRE)
          ||s.is(Blocks.POWDER_SNOW)||s.is(Blocks.LAVA)||s.is(BlockTags.LEAVES))return false;
        for(var q:List.of(p,p.above()))if(!l.getFluidState(q).isEmpty()||!l.getBlockState(q).isAir())return false;
        for(var d:Direction.Plane.HORIZONTAL){
            var q=p.relative(d);if(!loaded(l,q))return false;
            var near=l.getBlockState(q);
            if(!near.getFluidState().isEmpty()||near.is(Blocks.CACTUS)||near.is(Blocks.POWDER_SNOW)||near.is(Blocks.FIRE)
                ||near.is(Blocks.SOUL_FIRE)||near.is(Blocks.SWEET_BERRY_BUSH))return false;
        }
        return true;
    }
    static ChunkPos wildChunk(ChunkPos around,int index,long seed){
        var r=new Random(seed+0x9E3779B97F4A7C15L*index);
        int ring=4+Math.min(48,index/4);
        return new ChunkPos(around.x+r.nextInt(-ring,ring+1),around.z+r.nextInt(-ring,ring+1));
    }
    static BlockPos findWild(ServerLevel l,ChunkPos c,Random r){
        var chunk=l.getChunkSource().getChunkNow(c.x,c.z);
        if(chunk==null)return null;
        for(int i=0;i<14;i++){
            int x=c.getMinBlockX()+r.nextInt(2,14),z=c.getMinBlockZ()+r.nextInt(2,14);
            var at=l.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,new BlockPos(x,0,z));
            if(safe(l,at)&&wilderness(l,at))return at;
        }
        return null;
    }
    static Set<BlockPos> nativeAssignedBeds(ServerLevel l){
        Set<BlockPos> out=new HashSet<>();
        if(l.dimension()!=Level.OVERWORLD)return out;
        return dev.realwalkers.territory.TownChunkRoster.reservedHomes(l);
    }
    /** Conservative physical test: covered bounded dwelling, entrance, one free bed, no physical occupants or retail/work fixtures. */
    static Arrival verifiedHome(ServerLevel l,BlockPos bed,String town,Set<BlockPos> reserved){
        if(!loaded(l,bed)||reserved.contains(bed))return null;
        var family=l.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator world
            ?world.familyBedGroup(l.getSeed(),town,bed):List.<BlockPos>of();
        // Only the primary address can be independently assigned; the other beds remain part of the same household.
        if(!family.isEmpty()&&(!family.getFirst().equals(bed)||family.stream().anyMatch(reserved::contains)))return null;
        var s=l.getBlockState(bed);
        if(!(s.getBlock() instanceof BedBlock)||s.getValue(BedBlock.PART)!=BedPart.HEAD||s.getValue(BedBlock.OCCUPIED))return null;
        var poi=l.getPoiManager();
        if(poi.getType(bed).isPresent()&&poi.getFreeTickets(bed)<1)return null;
        var stand=neighbors(bed,s.getValue(BedBlock.FACING)).stream().filter(p->safe(l,p)&&underRoof(l,p)).findFirst().orElse(null);
        if(stand==null)return null;
        var claim=SettlementMap.get(l);
        var seen=new HashSet<BlockPos>();var open=new ArrayDeque<BlockPos>();open.add(stand);seen.add(stand);
        boolean door=false,withBed=false;
        while(!open.isEmpty()){
            var p=open.remove();
            if(seen.size()>112||p.distManhattan(stand)>13)return null;
            for(var q:List.of(p,p.above(),p.below())){
                var b=l.getBlockState(q);
                if(b.is(Blocks.SMITHING_TABLE)||b.is(Blocks.CRAFTING_TABLE)||b.is(Blocks.CARTOGRAPHY_TABLE)
                    ||b.is(Blocks.GRINDSTONE)||b.is(Blocks.LECTERN)||b.is(Blocks.BLAST_FURNACE)||
                    b.is(Blocks.STONECUTTER)||b.is(Blocks.BREWING_STAND)||b.is(Blocks.LOOM))return null;
            }
            for(var d:Direction.Plane.HORIZONTAL){
                var q=p.relative(d);if(!loaded(l,q))return null;
                if(!claim.settlementAt(new ChunkPos(q)).filter(town::equals).isPresent())continue;
                var b=l.getBlockState(q);
                if(b.getBlock() instanceof BedBlock){
                    var head=b.getValue(BedBlock.PART)==BedPart.HEAD?q:q.relative(b.getValue(BedBlock.FACING));
                    if(!bed.equals(head)&&!family.contains(head))return null;
                    if(bed.equals(head))withBed=true;
                    continue;
                }
                if(b.getBlock() instanceof DoorBlock){
                    door=true;var other=q.relative(d);
                    if(!loaded(l,other))return null;
                    // A roofed one-block doorstep is still outside if the next step
                    // along this doorway opens onto a safe, uncovered street.
                    var street=other.relative(d);
                    boolean coveredDoorstep=d.getAxis()==b.getValue(DoorBlock.FACING).getAxis()
                        &&safe(l,street)&&!underRoof(l,street);
                    if(!coveredDoorstep&&!family.isEmpty()&&d.getAxis()==b.getValue(DoorBlock.FACING).getAxis()&&safe(l,other)){
                        var farther=street.relative(d);
                        coveredDoorstep=safe(l,street)&&safe(l,farther)&&!underRoof(l,farther);
                    }
                    if(!coveredDoorstep&&safe(l,other)&&underRoof(l,other)&&seen.add(other))open.add(other);
                    continue;
                }
                if(safe(l,q)){
                    if(!underRoof(l,q))return null;
                    if(seen.add(q))open.add(q);
                }
            }
        }
        if(!door||!withBed)return null;
        var occupants=l.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,new AABB(stand).inflate(14,2,14),
            w->w.isAlive()&&!w.isSpectator()&&(w instanceof Walker||w instanceof net.minecraft.world.entity.npc.Villager||w instanceof ServerPlayer)
                &&(seen.contains(w.blockPosition())||w.getSleepingPos().filter(bed::equals).isPresent()
                  || w.getPersistentData().getCompound("GodoneTownDay").getLong("Bed")==bed.asLong()
                    &&w.getPersistentData().contains("GodoneTownDay",Tag.TAG_COMPOUND)));
        if(!occupants.isEmpty())return null;
        return new Arrival(stand,bed,town);
    }
    static List<BlockPos> neighbors(BlockPos bed,Direction facing){
        var result=new LinkedHashSet<BlockPos>();
        var foot=bed.relative(facing.getOpposite());
        for(var d:Direction.Plane.HORIZONTAL){
            result.add(bed.relative(d));
            result.add(foot.relative(d));
        }
        result.remove(bed);result.remove(foot);
        return new ArrayList<>(result);
    }
    static List<ChunkPos> candidateTowns(ServerLevel l,String faction){
        var map=SettlementMap.get(l);
        var entries=map.save(new CompoundTag(),l.registryAccess()).getCompound("Towns");
        var out=new LinkedHashSet<ChunkPos>();
        for(var town:entries.getAllKeys())if(acceptsTown(town,country(l,map,town),faction))out.addAll(map.town(town));
        return new ArrayList<>(out);
    }
    static Arrival findHouse(ServerLevel l,List<ChunkPos> candidates,Set<BlockPos> reserved,int start){
        var map=SettlementMap.get(l);int budget=Math.min(candidates.size(),14);
        for(int i=0;i<budget;i++){
            var c=candidates.get(Math.floorMod(start+i,candidates.size()));
            var chunk=l.getChunkSource().getChunkNow(c.x,c.z);
            if(chunk==null)continue;
            String town=map.settlementAt(c).orElse("");if(town.isEmpty())continue;
            var beds=new ArrayList<BlockPos>();
            chunk.getBlockEntities().forEach((pos,entity)->{if(entity instanceof BedBlockEntity)beds.add(pos);});
            beds.sort(Comparator.comparingLong(BlockPos::asLong));
            for(int j=0;j<Math.min(12,beds.size());j++){
                var p=beds.get(Math.floorMod(start+j,beds.size()));
                var home=verifiedHome(l,p,town,reserved);if(home!=null)return home;
            }
        }
        return null;
    }
    /**
     * Resolve a brand-new player's first Login packet. Returning vanilla's original empty
     * data on a failed bounded search leaves the tick-based safe retry available.
     */
    public static Optional<CompoundTag> firstLogin(ServerPlayer p,Optional<CompoundTag> original){
        var server=p.getServer();
        if(server==null||original.isPresent())return original;
        var choice=GodoneOriginRuntime.choice(server).orElse(null);
        if(choice==null)return original;
        var level=arrivalLevel(server,choice);
        if(level==null)return original;
        var db=data(server.overworld());
        if(db.arrivals.containsKey(p.getUUID()))return original;
        if(AngelOriginTutorial.angel(choice))return angelFirstLogin(p,level,db).or(()->original);
        var random=new Random(level.getSeed()^p.getUUID().getLeastSignificantBits());
        Arrival arrival=null;
        if(choice.kind()==GodoneOrigin.Kind.EXISTING){
            GodoneNaturalRealms.prepareBirth(level,choice.faction());
            var candidates=candidateTowns(level,choice.faction());
            Collections.shuffle(candidates,random);
            var natural=GodoneNaturalRealms.homes(level,choice.faction());
            candidates.sort(Comparator.comparingInt(c->natural.contains(c)?0:1));
            var reserved=nativeAssignedBeds(level);if(reserved==null)return original;
            for(var a:db.arrivals.values())if(a.house())reserved.add(a.bed);
            for(int i=0;i<Math.min(4,candidates.size());i++){
                var c=candidates.get(i);level.getChunk(c.x,c.z);
                arrival=findHouse(level,List.of(c),reserved,0);
                if(arrival!=null)break;
            }
        }else{
            var base=new ChunkPos(level.getSharedSpawnPos());
            for(int i=0;i<4;i++){
                var c=wildChunk(base,i,level.getSeed()^p.getUUID().getLeastSignificantBits());
                if(!level.getWorldBorder().isWithinBounds(c)||!wilderness(level,c.getMiddleBlockPosition(level.getSeaLevel())))continue;
                level.getChunk(c.x,c.z);
                var at=findWild(level,c,random);
                if(at!=null){arrival=new Arrival(at,null,"");break;}
            }
        }
        if(arrival==null&&ownVenue(choice)){
            var candidates=candidateTowns(level,choice.faction());var ref=new ChunkPos(level.getSharedSpawnPos());
            candidates.sort(Comparator.comparingInt(c->Math.abs(c.x-ref.x)+Math.abs(c.z-ref.z)));
            if(!candidates.isEmpty())arrival=districtAnchor(level,candidates.getFirst());
        }
        if(arrival==null)return original;
        var site=backgroundSite(level,choice,arrival);
        if(ownVenue(choice)&&site.isEmpty())return original;
        if(site.isPresent()){var q=site.get();arrival=new Arrival(q.born(),q.bed(),arrival.town());}
        var at=arrival.spawn;
        p.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,p.getYRot(),0);
        if(!choice.hardcore())p.setRespawnPosition(level.dimension(),arrival.house()?arrival.bed:at,0,!arrival.house(),false);
        civilianMembership(p,arrival);
        FarmOriginTutorial.enroll(p,choice,arrival);
        if(site.isPresent()&&CivicOriginTutorial.custom(choice))CivicOriginTutorial.enroll(p,choice,arrival.town(),site.get());
        db.arrivals.put(p.getUUID(),arrival);db.setDirty();
        var seed=new CompoundTag();seed.putString("Dimension",level.dimension().location().toString());
        LOG.info("GODONE_ORIGIN_FIRST_LOGIN dimension={} faction={} housing={}",level.dimension().location(),choice.faction(),arrival.house());
        return Optional.of(seed);
    }

    private static void hint(ServerPlayer p,Probe probe,long now,String line){
        if(now<probe.nextNotice)return;
        probe.nextNotice=now+240;p.displayClientMessage(Component.literal(line),true);
    }
    static Optional<CompoundTag> angelFirstLogin(ServerPlayer p,ServerLevel level,GodoneOriginSpawn db){
        if(level.dimension()!=angelgate.Gate.HEAVEN||db.arrivals.containsKey(p.getUUID()))return Optional.empty();
        var at=AngelOriginTutorial.arrival(level);if(at==null)return Optional.empty();
        p.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,180,0);
        p.setRespawnPosition(level.dimension(),at,180,true,false);
        AngelOriginTutorial.markNew(p,at);
        db.arrivals.put(p.getUUID(),new Arrival(at,null,"angel"));db.setDirty();
        var seed=new CompoundTag();seed.putString("Dimension",level.dimension().location().toString());
        LOG.info("GODONE_ANGEL_LESSON_FIRST_LOGIN dimension={} player={}",level.dimension().location(),p.getUUID());
        return Optional.of(seed);
    }
    private static boolean place(ServerLevel l,ServerPlayer p,GodoneOriginSpawn db,Probe probe,Arrival arrival,GodoneOrigin.Choice choice){
        var site=backgroundSite(l,choice,arrival);
        if(ownVenue(choice)&&site.isEmpty())return false;
        if(site.isPresent()){var q=site.get();arrival=new Arrival(q.born(),q.bed(),arrival.town());}
        var at=arrival.spawn;
        if(!p.teleportTo(l,at.getX()+.5,at.getY(),at.getZ()+.5,Set.of(),p.getYRot(),0))return false;
        if(choice.kind()!=GodoneOrigin.Kind.GODLESS)p.setRespawnPosition(l.dimension(),arrival.house()?arrival.bed:at,0,!arrival.house(),false);
        civilianMembership(p,arrival);
        FarmOriginTutorial.enroll(p,choice,arrival);
        if(site.isPresent()&&CivicOriginTutorial.custom(choice))CivicOriginTutorial.enroll(p,choice,arrival.town(),site.get());
        db.arrivals.put(p.getUUID(),arrival);db.setDirty();probe.release(l);probe.nextSearch=0;
        LOG.info("GODONE_ORIGIN_ARRIVAL dimension={} faction={} town={} player={} housing={}",l.dimension().location(),choice.faction(),arrival.town,p.getUUID(),arrival.house());return true;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        var s=event.getServer();
        if(s.getTickCount()<60||s.getTickCount()%10!=0)return;
        var choice=GodoneOriginRuntime.choice(s).orElse(null);
        if(choice==null)return;
        var l=arrivalLevel(s,choice);if(l==null)return;
        var now=l.getGameTime();var db=data(s.overworld());var probe=PROBES.computeIfAbsent(s,ignored->new Probe());
        var player=s.getPlayerList().getPlayers().stream().filter(p->p.isAlive()&&!p.isSpectator()&&!db.arrivals.containsKey(p.getUUID())).findFirst().orElse(null);
        if(player==null){probe.release(l);return;}
        if(AngelOriginTutorial.angel(choice)){
            var at=AngelOriginTutorial.arrival(l);if(at==null)return;
            AngelOriginTutorial.arriveLate(player,l,at);
            db.arrivals.put(player.getUUID(),new Arrival(at,null,"angel"));db.setDirty();return;
        }
        if(!player.getUUID().equals(probe.owner)){
            probe.release(l);probe.owner=player.getUUID();probe.scan=0;probe.nextSearch=0;probe.nextNotice=0;
        }
        if(now<probe.nextSearch)return;
        probe.nextSearch=now+10;
        if(probe.ticket!=null&&now-probe.ticketAt<70&&l.getChunkSource().getChunkNow(probe.ticket.x,probe.ticket.z)==null)return;
        var rnd=new Random(l.getSeed()^player.getUUID().getLeastSignificantBits());
        var parcels=choice.kind()==GodoneOrigin.Kind.EXISTING
            ?candidateTowns(l,choice.faction()):new ArrayList<ChunkPos>();
        if(choice.kind()==GodoneOrigin.Kind.EXISTING){
            if(parcels.isEmpty()){probe.release(l);probe.nextSearch=now+100;hint(player,probe,now,"该神明尚无已登记的城镇，不会改用其他阵营的房屋。");return;}
            if(ownVenue(choice)){
                var focus=new ChunkPos(player.blockPosition());
                parcels.sort(Comparator.comparingInt(c->Math.abs(c.x-focus.x)+Math.abs(c.z-focus.z)));
                // A workshop, estate or shelter is its own birthplace; never depend on another empty house.
                var target=parcels.get(Math.floorMod(probe.scan++,parcels.size()));
                if(l.getChunkSource().getChunkNow(target.x,target.z)==null){probe.load(l,target,now);return;}
                var anchor=districtAnchor(l,target);
                if(anchor!=null&&place(l,player,db,probe,anchor,choice))return;
                hint(player,probe,now,"正在检查这段出身的真实住处；不会把你安置进错误的建筑。");
                probe.nextSearch=now+30;return;
            }
            Collections.shuffle(parcels,rnd);
            // Prefer already inhabited/built sectors before surveying distant territory.
            parcels.sort(Comparator.comparingInt(c->l.getChunkSource().getChunkNow(c.x,c.z)==null?1:0));
            Set<BlockPos> reserved=nativeAssignedBeds(l);if(reserved==null){probe.release(l);probe.nextSearch=now+100;return;}
            for(var a:db.arrivals.values())if(a.house())reserved.add(a.bed);
            var prepared=GodoneNaturalRealms.homes(l,choice.faction());
            for(var c:prepared){
                if(l.getChunkSource().getChunkNow(c.x,c.z)==null){
                    if(probe.ticket==null)probe.load(l,c,now);
                    continue;
                }
                var naturalHome=findHouse(l,List.of(c),reserved,0);
                if(naturalHome!=null&&place(l,player,db,probe,naturalHome,choice))return;
            }
            if(!prepared.isEmpty()&&probe.ticket!=null&&now-probe.ticketAt<70)return;
            var home=findHouse(l,parcels,reserved,probe.scan);
            if(home!=null&&place(l,player,db,probe,home,choice))return;
            var target=parcels.get(Math.floorMod(probe.scan++,parcels.size()));
            if(l.getChunkSource().getChunkNow(target.x,target.z)==null)probe.load(l,target,now);else probe.release(l);
            hint(player,probe,now,"正在核验主世界阵营的空住宅，不会占用居民已有床位。");
        }else{
            var base=new ChunkPos(l.getSharedSpawnPos());
            var sampled=probe.ticket==null?null:findWild(l,probe.ticket,rnd);
            if(sampled!=null){place(l,player,db,probe,new Arrival(sampled,null,""),choice);return;}
            probe.release(l);
            for(int i=0;i<10;i++){
                var target=wildChunk(base,probe.scan++,l.getSeed()^player.getUUID().getLeastSignificantBits());
                if(!l.getWorldBorder().isWithinBounds(target)||!wilderness(l,target.getMiddleBlockPosition(l.getSeaLevel())))continue;
                var at=findWild(l,target,rnd);
                if(at!=null){place(l,player,db,probe,new Arrival(at,null,""),choice);return;}
                if(l.getChunkSource().getChunkNow(target.x,target.z)==null){probe.load(l,target,now);break;}
            }
            hint(player,probe,now,"正在寻找领地外结实、无水的安全落脚点。");
        }
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){var q=PROBES.remove(e.getServer());if(q!=null)GodoneOriginRuntime.choice(e.getServer()).map(c->arrivalLevel(e.getServer(),c)).ifPresent(q::release);}
    @SubscribeEvent public static void respawn(PlayerRespawnPositionEvent e){
        if(e.isFromEndFight()||!(e.getEntity() instanceof ServerPlayer p)||p.getServer()==null)return;
        var s=p.getServer();var choice=GodoneOriginRuntime.choice(s).orElse(null);
        if(choice==null||choice.kind()==GodoneOrigin.Kind.GODLESS)return;
        if(AngelOriginTutorial.angel(choice)){
            if(!AngelOriginTutorial.done(p)){
                var heaven=s.getLevel(angelgate.Gate.HEAVEN);
                var at=heaven==null?null:AngelOriginTutorial.arrival(heaven);
                if(at!=null)e.setDimensionTransition(new DimensionTransition(heaven,Vec3.atBottomCenterOf(at),Vec3.ZERO,180,0,e.getDimensionTransition().postDimensionTransition()));
            }
            return;
        }
        var l=s.overworld();var arrival=data(l).arrivals.get(p.getUUID());
        if(arrival==null||arrival.house())return; // Native bed handling owns established homes, including deliberate bed changes.
        var old=e.getDimensionTransition();
        if(safe(l,arrival.spawn)&&wilderness(l,arrival.spawn)){
            // A wild origin retains its own site even if another block was clicked as a bed.
            if(old.newLevel()!=l||old.pos().distanceToSqr(Vec3.atBottomCenterOf(arrival.spawn))>.2)
                e.setDimensionTransition(new DimensionTransition(l,Vec3.atBottomCenterOf(arrival.spawn),Vec3.ZERO,0,0,old.postDimensionTransition()));
            return;
        }
        var rnd=new Random(l.getSeed()^p.getUUID().getLeastSignificantBits()^l.getGameTime());
        ChunkPos base=new ChunkPos(arrival.spawn);
        for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
            var test=findWild(l,new ChunkPos(base.x+x,base.z+z),rnd);
            if(test==null)continue;
            e.setDimensionTransition(new DimensionTransition(l,Vec3.atBottomCenterOf(test),Vec3.ZERO,0,0,old.postDimensionTransition()));
            p.setRespawnPosition(l.dimension(),test,0,true,false);
            var db=data(l);db.arrivals.put(p.getUUID(),new Arrival(test,null,""));db.setDirty();return;
        }
        // Origin can have been claimed or destroyed; retry next tick instead of teleporting into unsafe terrain.
        var db=data(l);db.arrivals.remove(p.getUUID());db.setDirty();
    }
    static GodoneOriginSpawn load(CompoundTag n,HolderLookup.Provider p){
        var db=new GodoneOriginSpawn();
        for(var tag:n.getList("Arrivals",Tag.TAG_COMPOUND)){
            var row=(CompoundTag)tag;
            if(!row.hasUUID("Player")||!row.contains("Spawn",Tag.TAG_LONG))continue;
            db.arrivals.put(row.getUUID("Player"),new Arrival(BlockPos.of(row.getLong("Spawn")),
                row.contains("Bed",Tag.TAG_LONG)?BlockPos.of(row.getLong("Bed")):null,row.getString("Town")));
        }
        return db;
    }
    @Override public CompoundTag save(CompoundTag out,HolderLookup.Provider provider){
        var rows=new ListTag();
        arrivals.forEach((id,a)->{var n=new CompoundTag();n.putUUID("Player",id);n.putLong("Spawn",a.spawn.asLong());
            if(a.house())n.putLong("Bed",a.bed.asLong());n.putString("Town",a.town);rows.add(n);});
        out.put("Arrivals",rows);return out;
    }
}
