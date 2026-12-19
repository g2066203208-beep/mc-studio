package dev.realwalkers.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.realwalkers.territory.TerritoryHundredPlan;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;
import java.util.*;

/** Explicit opt-in generator: a seed fixes the street/lot plan before the first chunk is filled. */
@EventBusSubscriber(modid="realwalkers",bus=EventBusSubscriber.Bus.MOD)
public final class CityFirstGenerator extends NoiseBasedChunkGenerator {
    public static final int ATLAS_ORIGIN=-15;
    private static final int R=CityFirstLayout.RADIUS;
    public static final MapCodec<CityFirstGenerator> CODEC=RecordCodecBuilder.mapCodec(i->i.group(
        BiomeSource.CODEC.fieldOf("biome_source").forGetter(CityFirstGenerator::getBiomeSource),
        NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(CityFirstGenerator::generatorSettings),
        Codec.intRange(1,NeighborhoodPocket.REVISION).optionalFieldOf("layout_revision",1).forGetter(g->g.revision)
    ).apply(i,CityFirstGenerator::new));
    private static final int REACH=R+5;
    private final int revision;
    private volatile Atlas known;
    private record Atlas(long seed,List<City> ordered,Map<String,City> towns,Map<Long,City> chunks){}
    private record City(String town,int x,int z,int floor,int faction,TerritoryHundredPlan.Claim claim){}
    public record CivicDesks(BlockPos squad,BlockPos property){}
    public CityFirstGenerator(BiomeSource source,Holder<NoiseGeneratorSettings> noise){this(source,noise,NeighborhoodPocket.REVISION);}
    public CityFirstGenerator(BiomeSource source,Holder<NoiseGeneratorSettings> noise,int revision){
        super(source,noise);this.revision=revision;
    }
    public List<ChunkPos> primaryBuildChunks(long seed){
        var city=atlas(seed).ordered.getFirst();var out=new ArrayList<ChunkPos>();
        int xmin=revision>=2?city.claim.minX():city.x-R,xmax=revision>=2?city.claim.maxX():city.x+R;
        int zmin=revision>=2?city.claim.minZ():city.z-R,zmax=revision>=2?city.claim.maxZ():city.z+R;
        for(int z=zmin;z<=zmax;z++)for(int x=xmin;x<=xmax;x++)if(city.claim.owns(x,z))out.add(new ChunkPos(x,z));
        out.sort(Comparator.comparingInt(c->Math.abs(c.x-city.x)+Math.abs(c.z-city.z)));
        return List.copyOf(out);
    }
    @Override protected MapCodec<? extends ChunkGenerator> codec(){return CODEC;}
    @SubscribeEvent public static void register(RegisterEvent e){
        e.register(Registries.CHUNK_GENERATOR,net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("realwalkers","city_first"),()->CODEC);
    }
    public static List<TerritoryHundredPlan.Claim> claims(long seed){
        return TerritoryHundredPlan.make(seed,ATLAS_ORIGIN,ATLAS_ORIGIN,key->false);
    }
    private Atlas atlas(long seed){
        var existing=known;
        if(existing!=null&&existing.seed==seed)return existing;
        return plan(seed);
    }
    private synchronized Atlas plan(long seed){
        if(known!=null&&known.seed==seed)return known;
        var out=new ArrayList<City>();
        var towns=new HashMap<String,City>();
        var chunks=new HashMap<Long,City>();
        for(var c:claims(seed)){
            int n=out.size();
            int y=Math.max(getSeaLevel()+11,72)+Math.floorMod(Long.hashCode(seed)^n*47,6);
            var city=new City(c.id(),c.centerX()>>4,c.centerZ()>>4,y,n,c);
            out.add(city);towns.put(city.town,city);
            if(revision>=2){
                int margin=revision>=3?4:2;
                for(int z=c.minZ()-margin;z<=c.maxZ()+margin;z++)for(int x=c.minX()-margin;x<=c.maxX()+margin;x++){
                    long k=ChunkPos.asLong(x,z);
                    if(c.owns(x,z))chunks.put(k,city);
                    else if(revision>=3){
                        var old=chunks.get(k);
                        if(old==null||outsideDistance(c,x,z)<outsideDistance(old.claim,x,z))chunks.put(k,city);
                    }else chunks.putIfAbsent(k,city);
                }
                continue;
            }
            for(int dz=-REACH;dz<=REACH;dz++)for(int dx=-REACH;dx<=REACH;dx++){
                if(!c.owns(city.x+dx,city.z+dz))throw new IllegalStateException("Site exceeds claim: "+city.town);
                if(chunks.putIfAbsent(ChunkPos.asLong(city.x+dx,city.z+dz),city)!=null)
                    throw new IllegalStateException("Overlapping city pads: "+city.town);
            }
        }
        return known=new Atlas(seed,List.copyOf(out),Map.copyOf(towns),Map.copyOf(chunks));
    }
    private static int outsideDistance(TerritoryHundredPlan.Claim c,int x,int z){
        return Math.max(ClaimTerrainBlend.gap(x,c.minX(),c.maxX()),ClaimTerrainBlend.gap(z,c.minZ(),c.maxZ()));
    }
    public boolean reserved(long seed,ChunkPos pos){
        if(revision>=2){
            var a=atlas(seed).chunks.get(pos.toLong());
            return a!=null&&(ClaimCityLayout.approach(a.claim,pos.x,pos.z)!=0||
                a.claim.owns(pos.x,pos.z)&&(ClaimCityLayout.parcel(a.claim,pos.x,pos.z,seed,a.faction,revision).use()!=CityFirstLayout.Use.GARDEN||
                    reservedSale(seed,a,pos)));
        }
        var a=near(seed,pos,R+4);
        return a!=null&&(Math.max(Math.abs(pos.x-a.x),Math.abs(pos.z-a.z))<=R+1||
            CityFirstLayout.apronChunk(pos.x-a.x,pos.z-a.z,1));
    }
    public Optional<CivicDesks> civicDesks(long seed,String town){
        return Optional.ofNullable(atlas(seed).towns.get(town))
            .map(c->{
                var hall=revision>=10?OldTownRoadPlan.forClaim(c.claim,seed,c.faction,true,revision>=13,revision>=14,revision>=16,revision).hall:null;
                return hall==null?desks((c.x+1)*16,c.floor,(c.z+1)*16):CivicHallBuilding.desks(hall,c.floor);
            });
    }
    public Optional<BlockPos> worshipLectern(long seed,String town){
        if(revision<13)return Optional.empty();
        var city=atlas(seed).towns.get(town);
        if(city==null)return Optional.empty();
        var site=OldTownRoadPlan.forClaim(city.claim,seed,city.faction,true,true,revision>=14,revision>=16,revision).chapel;
        return site==null?Optional.empty():Optional.of(ChapterChurch.lectern(site,city.floor));
    }
    public record PrecinctPins(BlockPos office,BlockPos report,BlockPos notices,BlockPos prison,
                               Direction outward,List<BlockPos> cells){}
    public Optional<PrecinctPins> precinct(long seed,String town){
        if(revision<14)return Optional.empty();
        var city=atlas(seed).towns.get(town);
        if(city==null)return Optional.empty();
        var site=OldTownRoadPlan.forClaim(city.claim,seed,city.faction,true,true,true,revision>=16,revision).precinct;
        return site==null?Optional.empty():Optional.of(PrecinctBuilding.pins(site,city.floor,revision>=15));
    }
    public record MarketSite(BlockPos entrance, Direction inward, int width, int shopCount) {}
    public Optional<MarketSite> marketSite(long seed,String town){
        if(revision<16)return Optional.empty();
        var city=atlas(seed).towns.get(town);
        if(city==null)return Optional.empty();
        var site=OldTownRoadPlan.forClaim(city.claim,seed,city.faction,true,true,true,true,revision).market;
        if(site==null)return Optional.empty();
        int port=site.port()*16+8;
        return Optional.of(new MarketSite(new BlockPos(site.worldX(port,0),city.floor+1,site.worldZ(port,0)),
            Direction.fromDelta(-site.dx(),0,-site.dz()),site.width(),revision>=26?MarketCourt.shops(site.width()):2*MarketQuarter.units(site)));
    }
    public record MarketWorkplace(BlockPos counter,BlockPos stockStand,BlockPos stock,BlockPos display,BlockPos table){}
    public List<MarketWorkplace> marketWorkplaces(long seed,String town){
        if(revision<26)return List.of();
        var city=atlas(seed).towns.get(town);
        if(city==null)return List.of();
        var site=OldTownRoadPlan.forClaim(city.claim,seed,city.faction,true,true,true,true,revision).market;
        return site==null?List.of():MarketCourt.workplaces(site,city.floor+1);
    }
    public List<BlockPos> marketWalk(long seed,String town,BlockPos from,BlockPos to){
        if(revision<26)return List.of();
        var city=atlas(seed).towns.get(town);
        if(city==null)return List.of();
        var site=OldTownRoadPlan.forClaim(city.claim,seed,city.faction,true,true,true,true,revision).market;
        if(site==null)return List.of();
        boolean inFrom=site.owns(from.getX()>>4,from.getZ()>>4)&&from.getY()==city.floor+1;
        boolean inTo=site.owns(to.getX()>>4,to.getZ()>>4)&&to.getY()==city.floor+1;
        if(inTo){
            var inside=MarketCourt.approach(site,to);
            if(inside.isEmpty())return List.of();
            var portal=inside.getFirst();
            var result=new ArrayList<>(neighborhoodStreets(seed,town,from,portal));
            if(result.isEmpty()||!result.getLast().equals(portal))result.add(portal);
            result.addAll(inside.subList(1,inside.size()));
            return List.copyOf(result);
        }
        if(inFrom){
            var inside=MarketCourt.approach(site,from);
            if(inside.isEmpty())return List.of();
            var portal=inside.getFirst();
            var outward=new ArrayList<>(inside.reversed());
            outward.addAll(neighborhoodStreets(seed,town,portal,to));
            return List.copyOf(outward);
        }
        return List.of();
    }
    public record InnSite(BlockPos door,BlockPos frontDesk,BlockPos oven,BlockPos pantry,BlockPos kitchen,
                          BlockPos diners,BlockPos court,BlockPos orders,List<BlockPos> beds,List<InnTable> tables){}
    public record InnTable(int number,BlockPos menu,BlockPos standing,BlockPos tray){}
    public Optional<InnSite> innSite(long seed,String town){
        if(revision<18)return Optional.empty();
        var city=atlas(seed).towns.get(town);
        if(city==null)return Optional.empty();
        var p=OldTownRoadPlan.forClaim(city.claim,seed,city.faction,true,true,true,true,revision).inn;
        return p==null?Optional.empty():Optional.of(renovatedInn(city)?TimberInn.pins(p,city.floor):CityInn.pins(p,city.floor));
    }
    public List<BlockPos> innGuestRoute(long seed,String town,BlockPos bed){
        var city=atlas(seed).towns.get(town);
        if(city==null||!renovatedInn(city))return List.of();
        var p=OldTownRoadPlan.forClaim(city.claim,seed,city.faction,true,true,true,true,revision).inn;
        return p==null?List.of():TimberInn.guestRoute(p,city.floor,bed);
    }
    public record Pen(BlockPos center,int species){}
    public record ForestryPins(BlockPos entry,BlockPos saw,BlockPos stock,BlockPos stack,Direction outward){}
    public Optional<ForestryPins> forestryPins(long seed,String town){
        if(revision<ForestryYard.REVISION)return Optional.empty();
        var city=atlas(seed).towns.get(town);
        if(city==null)return Optional.empty();
        var plan=OldTownRoadPlan.forClaim(city.claim,seed,city.faction,true,true,true,true,revision);
        var site=plan.forestryYard();
        return site==null?Optional.empty():Optional.of(ForestryYard.pins(site,city.floor));
    }
    public record FisherPins(BlockPos roadDoor,BlockPos waterDoor,BlockPos desk,BlockPos barrel,BlockPos bed,BlockPos landing,Direction landward){}
    public Optional<FisherPins> fisherPins(long seed,String town){
        if(revision<FishingHut.REVISION)return Optional.empty();
        var city=atlas(seed).towns.get(town);
        if(city==null)return Optional.empty();
        var plan=OldTownRoadPlan.forClaim(city.claim,seed,city.faction,true,true,true,true,revision);
        return Optional.ofNullable(plan.landscape==null?null:FishingHut.pins(plan.landscape,city.floor));
    }
    public record AgricultureSite(BlockPos granary,BlockPos fields,BlockPos ranch,List<Pen> pens,int fieldChunks,int ranchChunks){}
    public Optional<AgricultureSite> agriculture(long seed,String town){
        if(revision<19)return Optional.empty();
        var city=atlas(seed).towns.get(town);
        if(city==null)return Optional.empty();
        return Optional.ofNullable(FoodDistrict.pins(OldTownRoadPlan.forClaim(city.claim,seed,city.faction,true,true,true,true,revision)
            .food(seed,city.faction,revision>=20),city.floor));
    }
    public record FoodRoute(BlockPos loading,BlockPos farmEntry,List<BlockPos> cropTargets,
                            List<BlockPos> fieldWaypoints,List<BlockPos> innWaypoints){}
    public Optional<FoodRoute> foodRoute(long seed,String town){
        if(revision<19)return Optional.empty();
        var city=atlas(seed).towns.get(town);
        if(city==null)return Optional.empty();
        var plan=OldTownRoadPlan.forClaim(city.claim,seed,city.faction,true,true,true,true,revision);
        return Optional.ofNullable(FoodDistrict.route(plan.food(seed,city.faction,revision>=20),plan,seed,city.floor,revision));
    }
    public record SaleFrontage(ChunkPos chunk,Direction street){}
    // Only unbuilt gaps next to actual housing; a field, civic lot, road or wall never enters the sale survey.
    private record SaleKey(long seed,String town){}
    private final Map<SaleKey,List<SaleFrontage>> saleSurvey=new java.util.concurrent.ConcurrentHashMap<>();
    public List<SaleFrontage> saleFrontages(long seed,String town){
        return saleSurvey.computeIfAbsent(new SaleKey(seed,town),k->findSaleFrontages(k.seed(),k.town()));
    }
    private boolean reservedSale(long seed,City city,ChunkPos p){
        return revision>=23&&saleFrontages(seed,city.claim.id()).stream().anyMatch(f->f.chunk().equals(p));
    }
    private List<SaleFrontage> findSaleFrontages(long seed,String town){
        var city=atlas(seed).towns.get(town);
        if(city==null||revision<22)return List.of();
        var c=city.claim;int zoningRevision=Math.min(revision,24);
        var candidates=new ArrayList<SaleFrontage>();
        for(int x=c.minX()+2;x<=c.maxX()-2;x++)for(int z=c.minZ()+2;z<=c.maxZ()-2;z++){
            if(Math.abs(x-city.x)+Math.abs(z-city.z)<4)continue;
            if(ClaimCityLayout.parcel(c,x,z,seed,city.faction,zoningRevision).use()!=CityFirstLayout.Use.GARDEN)continue;
            boolean nearHomes=false;Direction front=null;
            for(var dir:Direction.Plane.HORIZONTAL){
                int nx=x+dir.getStepX(),nz=z+dir.getStepZ();
                var use=ClaimCityLayout.parcel(c,nx,nz,seed,city.faction,zoningRevision).use();
                if(use==CityFirstLayout.Use.HOME)nearHomes=true;
                else if(use==CityFirstLayout.Use.STREET&&front==null)front=dir;
            }
            if(front==null)continue;
            for(int dz=-3;dz<=3&&!nearHomes;dz++)for(int dx=-3;dx<=3;dx++){
                if(Math.abs(dx)+Math.abs(dz)>3)continue;
                if(ClaimCityLayout.parcel(c,x+dx,z+dz,seed,city.faction,zoningRevision).use()==CityFirstLayout.Use.HOME){
                    nearHomes=true;break;
                }
            }
            if(nearHomes)candidates.add(new SaleFrontage(new ChunkPos(x,z),front));
        }
        candidates.sort(Comparator.comparingInt(f->Math.abs(f.chunk().x-city.x)+Math.abs(f.chunk().z-city.z)));
        return revision>=23?List.copyOf(candidates.subList(0,Math.min(2,candidates.size()))):List.copyOf(candidates);
    }
    public List<BlockPos> neighborhoodStreets(long seed,String town,BlockPos from,BlockPos to){
        var city=atlas(seed).towns.get(town);
        if(city==null||revision<22)return List.of();
        var roads=OldTownRoadPlan.forClaim(city.claim,seed,city.faction,true,true,true,true,revision);
        var start=nearestStreet(roads,new ChunkPos(from));
        var goal=nearestStreet(roads,new ChunkPos(to));
        if(start==null||goal==null)return List.of();
        var end=new ArrayDeque<ChunkPos>();var previous=new HashMap<ChunkPos,ChunkPos>();
        end.add(start);previous.put(start,null);
        while(!end.isEmpty()){
            var here=end.remove();
            if(here.equals(goal)){
                var result=new ArrayList<BlockPos>();
                for(var q=here;q!=null;q=previous.get(q))result.add(new BlockPos(q.getMiddleBlockX(),city.floor+1,q.getMiddleBlockZ()));
                java.util.Collections.reverse(result);result.add(to);return List.copyOf(result);
            }
            for(var dir:Direction.Plane.HORIZONTAL){
                var next=new ChunkPos(here.x+dir.getStepX(),here.z+dir.getStepZ());
                if(roads.road(next.x,next.z)&&!previous.containsKey(next)){previous.put(next,here);end.add(next);}
            }
        }
        return List.of();
    }
    private static ChunkPos nearestStreet(OldTownRoadPlan roads,ChunkPos from){
        ChunkPos best=null;int distance=5;
        for(int z=-4;z<=4;z++)for(int x=-4;x<=4;x++){
            int d=Math.abs(x)+Math.abs(z);
            if(d<distance&&roads.road(from.x+x,from.z+z)){best=new ChunkPos(from.x+x,from.z+z);distance=d;}
        }
        return best;
    }
    public List<BlockPos> familyBedGroup(long seed,String town,BlockPos position){
        var city=atlas(seed).towns.get(town);
        if(city==null||!familyHomesteads(city))return List.of();
        var chunk=new ChunkPos(position);
        var lot=ClaimCityLayout.parcel(city.claim,chunk.x,chunk.z,seed,city.faction,revision);
        if(lot.use()!=CityFirstLayout.Use.HOME||reservedSale(seed,city,chunk))return List.of();
        return FamilyHomestead.memberBeds(chunk.getMinBlockX(),city.floor,chunk.getMinBlockZ(),lot);
    }
    public List<BlockPos> homeBeds(long seed,String town){
        var city=atlas(seed).towns.get(town);
        if(city==null)return List.of();
        var beds=new ArrayList<BlockPos>();
        int radius=revision>=12?8:R-1;
        int xmin=revision>=25?city.claim.minX()-city.x:-radius,xmax=revision>=25?city.claim.maxX()-city.x:radius;
        int zmin=revision>=25?city.claim.minZ()-city.z:-radius,zmax=revision>=25?city.claim.maxZ()-city.z:radius;
        for(int v=zmin;v<=zmax;v++)for(int u=xmin;u<=xmax;u++){
            var lot=revision>=2?ClaimCityLayout.parcel(city.claim,city.x+u,city.z+v,seed,city.faction,revision):
                CityFirstLayout.at(u,v,seed,city.faction);
            if(lot.use()!=CityFirstLayout.Use.HOME||revision>=25&&reservedSale(seed,city,new ChunkPos(city.x+u,city.z+v)))continue;
            int x=(city.x+u)*16,z=(city.z+v)*16;
            if(familyHomesteads(city))beds.add(FamilyHomestead.primaryBed(x,city.floor,z,lot));
            else if(architecture(city))beds.addAll(ResidentialArchitecture.beds(x,city.floor,z,lot,DenseTownFabric.rows(u,v,lot,revision)));
            else if(revision>=12&&DenseTownFabric.rows(u,v,lot,revision)){
                beds.add(DenseTownFabric.bed(x,city.floor,z,lot,0));
                beds.add(DenseTownFabric.bed(x,city.floor,z,lot,1));
            }else beds.add(homeBed(x,city.floor,z,CityFirstLayout.profile(city.faction)));
        }
        beds.sort(Comparator.comparingInt((BlockPos b)->Math.abs((b.getX()>>4)-city.x)+Math.abs((b.getZ()>>4)-city.z))
            .thenComparingLong(BlockPos::asLong));
        return List.copyOf(beds);
    }
    private static BlockPos homeBed(int x,int y,int z,CityFirstLayout.Profile profile){
        return new BlockPos(x+profile.homeInset()+2,y+1,z+profile.homeInset()+3);
    }
    private static CivicDesks desks(int x,int y,int z){
        return new CivicDesks(new BlockPos(x+5,y+2,z+11),new BlockPos(x+10,y+2,z+11));
    }
    public BlockPos primarySpawn(long seed){
        var c=atlas(seed).ordered.getFirst();return new BlockPos(c.x*16+8,c.floor+1,c.z*16+8);
    }
    private City near(long seed,ChunkPos p,int radius){
        var c=atlas(seed).chunks.get(p.toLong());
        return c!=null&&Math.abs(p.x-c.x)<=radius&&Math.abs(p.z-c.z)<=radius?c:null;
    }
    @Override public void createStructures(RegistryAccess regs,ChunkGeneratorStructureState structures,
            StructureManager manager,ChunkAccess chunk,StructureTemplateManager templates){
        if((revision>=2||near(structures.getLevelSeed(),chunk.getPos(),R+2)==null)
            &&!reserved(structures.getLevelSeed(),chunk.getPos()))
            super.createStructures(regs,structures,manager,chunk,templates);
    }
    @Override public void buildSurface(WorldGenRegion region,StructureManager manager,RandomState rng,ChunkAccess chunk){
        var city=revision>=2?atlas(region.getSeed()).chunks.get(chunk.getPos().toLong()):
            near(region.getSeed(),chunk.getPos(),R+5);
        // Natural noise fills bedrock/underground first; city pads intentionally trump surface ecology.
        super.buildSurface(region,manager,rng,chunk);
        if(city==null)return;
        if(revision>=2){buildClaimSurface(region,rng,chunk,city);BuildingSlabAudit.generated(chunk);return;}
        var cp=chunk.getPos();
        int ux=cp.x-city.x,uz=cp.z-city.z;
        var lot=CityFirstLayout.at(ux,uz,region.getSeed(),city.faction);
        // Samples come from seeded noise, never from another (possibly unfinished) chunk.
        boolean ns=ux>=-1&&ux<=1&&Math.abs(uz)>R;
        boolean ew=uz>=-1&&uz<=1&&Math.abs(ux)>R;
        int reach=(ns?uz:ux)<0?CityFirstLayout.EDGE_LOW-CityFirstLayout.APPROACH_LENGTH:
            CityFirstLayout.EDGE_HIGH+CityFirstLayout.APPROACH_LENGTH;
        int end=ns||ew?getBaseHeight(city.x*16+(ew?reach:7),city.z*16+(ns?reach:7),
            Heightmap.Types.WORLD_SURFACE_WG,chunk,rng)-1:city.floor;
        end=Math.max(end,getSeaLevel()+1);
        for(int z=0;z<16;z++)for(int x=0;x<16;x++){
            int wx=cp.getMinBlockX()+x,wz=cp.getMinBlockZ()+z;
            int ax=wx-city.x*16,az=wz-city.z*16;
            int d=Math.max(Math.max(-R*16-ax,ax-((R+1)*16-1)),Math.max(-R*16-az,az-((R+1)*16-1)));
            double mix=CityFirstLayout.weight(d);
            int run=CityFirstLayout.gateRun(ax,az);
            double apron=run==0?0:CityFirstLayout.apronWeight(run,CityFirstLayout.gateOffset(ax,az));
            if(mix<=0&&apron<=0)continue;
            int top=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z);
            double naturalBlend=top+(city.floor-top)*mix;
            int roadY=CityFirstLayout.approachGrade(city.floor,end,run);
            int floor=(int)Math.round(naturalBlend+(roadY-naturalBlend)*apron);
            floor=Math.max(chunk.getMinBuildHeight()+8,Math.min(chunk.getMaxBuildHeight()-20,floor));
            boolean pave=CityFirstLayout.pavedApproach(ax,az);
            if(d<=0||floor!=top||pave)grade(chunk,wx,wz,top,floor,d<=0);
            if(pave)put(chunk,wx,floor,wz,run<=16?stone(CityFirstLayout.profile(city.faction).palette()):Blocks.COARSE_DIRT);
        }
        if(lot.use()!=CityFirstLayout.Use.OUTSIDE)place(chunk,city,lot,ux,uz);
        BuildingSlabAudit.generated(chunk);
        Heightmap.primeHeightmaps(chunk,EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
    }
    private void buildClaimSurface(WorldGenRegion region,RandomState rng,ChunkAccess chunk,City city){
        var cp=chunk.getPos();var claim=city.claim;
        var lot=ClaimCityLayout.parcel(claim,cp.x,cp.z,region.getSeed(),city.faction,revision);
        int u=cp.x-city.x,v=cp.z-city.z;
        int edge=ClaimCityLayout.edge(claim,cp.x,cp.z),gate=ClaimCityLayout.gate(claim,cp.x,cp.z);
        if(reservedSale(region.getSeed(),city,cp)){
            for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                int wx=cp.getMinBlockX()+x,wz=cp.getMinBlockZ()+z;
                grade(chunk,wx,wz,chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z),city.floor,true);
                capVoid(chunk,wx,wz,city.floor);
            }
            Heightmap.primeHeightmaps(chunk,EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
            return;
        }
        if(revision>=3&&(lot.use()==CityFirstLayout.Use.GARDEN||lot.use()==CityFirstLayout.Use.OUTSIDE)){
            blendClaimTerrain(region,rng,chunk,city,lot.use()==CityFirstLayout.Use.GARDEN);
            if(revision>=NeighborhoodPocket.REVISION&&architecture(city)&&lot.use()==CityFirstLayout.Use.GARDEN
                &&NeighborhoodPocket.access(claim,cp.x,cp.z,region.getSeed(),city.faction,lot,revision))
                NeighborhoodPocket.build(chunk,city.floor,lot);
            return;
        }
        if(lot.use()==CityFirstLayout.Use.GARDEN)return; // keep real grove/park terrain and ecology
        if(lot.use()==CityFirstLayout.Use.OUTSIDE){
            int face=ClaimCityLayout.approach(claim,cp.x,cp.z);
            if(face==0)return;
            boolean horizontal=(face&3)!=0;
            int wall=switch(face){
                case 1->claim.minX()*16;case 2->(claim.maxX()+1)*16-1;
                case 4->claim.minZ()*16;default->(claim.maxZ()+1)*16-1;
            },sign=face==1||face==4?-1:1;
            int end=getBaseHeight(horizontal?wall+sign*32:city.x*16+7,
                horizontal?city.z*16+7:wall+sign*32,Heightmap.Types.WORLD_SURFACE_WG,chunk,rng)-1;
            end=Math.max(getSeaLevel()+1,end);
            for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                int cross=horizontal?z:x;
                if(cross<2||cross>12)continue;
                int wx=cp.getMinBlockX()+x,wz=cp.getMinBlockZ()+z;
                int run=Math.abs((horizontal?wx:wz)-wall);
                int target=city.floor+Math.clamp(end-city.floor,-6,6)*Math.max(0,run-8)/24;
                grade(chunk,wx,wz,chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z),target,false);
                put(chunk,wx,target,wz,run<=12?stone(CityFirstLayout.profile(city.faction).palette()):Blocks.COARSE_DIRT);
            }
            Heightmap.primeHeightmaps(chunk,EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
            return;
        }
        var nature=lot.use()==CityFirstLayout.Use.POND||lot.use()==CityFirstLayout.Use.WOODLAND?
            OldTownRoadPlan.forClaim(claim,region.getSeed(),city.faction,true,true,true,true,revision):null;
        var scenic=nature==null?null:nature.landscape;
        var yard=revision>=ForestryYard.REVISION&&scenic!=null&&lot.use()==CityFirstLayout.Use.WOODLAND?
            nature.forestryYard():null;
        for(int z=0;z<16;z++)for(int x=0;x<16;x++){
            int wx=cp.getMinBlockX()+x,wz=cp.getMinBlockZ()+z;
            int top=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z);
            int floor=scenic==null||yard!=null&&yard.reserves(wx,wz)?city.floor:scenic.ground(wx,wz,city.floor);
            grade(chunk,wx,wz,top,floor,true);
            if(revision>=3)capVoid(chunk,wx,wz,floor);
        }
        if(scenic!=null){
            scenic.plant(chunk,city.floor,yard);
            if(yard!=null)ForestryYard.build(chunk,yard,city.floor);
            if(revision>=FishingHut.REVISION&&lot.use()==CityFirstLayout.Use.POND)
                FishingHut.build(chunk,scenic,city.floor,revision>=WaterfrontCraft.REVISION);
            Heightmap.primeHeightmaps(chunk,EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
            return;
        }
        var hall=revision>=10&&lot.use()==CityFirstLayout.Use.HALL?
            OldTownRoadPlan.forClaim(claim,region.getSeed(),city.faction,true,revision>=13,revision>=14,revision>=16,revision).hall:null;
        if(hall!=null&&hall.owns(cp.x,cp.z)){
            boolean newHall=architecture(city)&&revision>=CivicArchitecture.HALL_REVISION;
            CivicHallBuilding.build(chunk,hall,city.floor,CityFirstLayout.profile(city.faction).palette(),revision,newHall);
            if(architecture(city)&&!newHall)CivicArchitecture.hall(chunk,hall,city.floor,secureArchitecture(city));
        }
        else if(revision>=13&&lot.use()==CityFirstLayout.Use.CHAPEL){
            var church=OldTownRoadPlan.forClaim(claim,region.getSeed(),city.faction,true,true,revision>=14,revision>=16,revision).chapel;
            if(church!=null){
                ChapterChurch.build(chunk,church,city.floor,CityFirstLayout.profile(city.faction).palette());
                if(architecture(city)){
                    boolean monument=revision>=CivicArchitecture.MONUMENT_REVISION;
                    CivicArchitecture.church(chunk,church,city.floor,monument);
                    if(monument)CivicArchitecture.churchMonument(chunk,church,city.floor);
                }
            }
        }
        else if(revision>=14&&lot.use()==CityFirstLayout.Use.PRECINCT){
            var station=OldTownRoadPlan.forClaim(claim,region.getSeed(),city.faction,true,true,true,revision>=16,revision).precinct;
            if(station!=null){
                boolean watch=architecture(city)&&revision>=CivicArchitecture.WATCH_REVISION;
                PrecinctBuilding.build(chunk,station,city.floor,CityFirstLayout.profile(city.faction).palette(),revision>=15,secureArchitecture(city),watch);
                if(architecture(city)){
                    if(revision>=CivicArchitecture.DISTRICT_REVISION)CivicArchitecture.precinctDistrict(chunk,station,city.floor,!watch);
                    else CivicArchitecture.precinct(chunk,station,city.floor,secureArchitecture(city));
                }
            }
        }
        else if(revision>=19&&(lot.use()==CityFirstLayout.Use.FARM||lot.use()==CityFirstLayout.Use.RANCH)){
            var town=OldTownRoadPlan.forClaim(claim,region.getSeed(),city.faction,true,true,true,true,revision);
            var food=town.food(region.getSeed(),city.faction,revision>=20);
            FoodDistrict.build(chunk,food,city.floor,region.getSeed(),city.faction,
                revision>=21&&food.broad()?town.fieldTracks(region.getSeed(),city.faction,revision>=22):null,architecture(city));
            if(districtArchitecture(city))RuralCraftFinish.build(chunk,food,city.floor);
            if(revision>=FishingHut.GATE_REVISION)FishingHut.gateToBank(chunk,town.landscape,city.floor);
        }
        else if(revision>=18&&lot.use()==CityFirstLayout.Use.INN){
            var inn=OldTownRoadPlan.forClaim(claim,region.getSeed(),city.faction,true,true,true,true,revision).inn;
            if(inn!=null){
                if(renovatedInn(city))TimberInn.build(chunk,inn,city.floor,revision>=TimberInn.REVISION);
                else CityInn.build(chunk,inn,city.floor,CityFirstLayout.profile(city.faction).palette(),architecture(city),secureArchitecture(city),districtArchitecture(city));
            }
        }
        else if(revision>=16&&lot.use()==CityFirstLayout.Use.MARKET){
            var market=OldTownRoadPlan.forClaim(claim,region.getSeed(),city.faction,true,true,true,true,revision).market;
            if(market!=null&&market.owns(cp.x,cp.z)){
                int palette=CityFirstLayout.profile(city.faction).palette();
                if(revision>=26)MarketCourt.build(chunk,market,city.floor,palette,region.getSeed(),architecture(city),districtArchitecture(city));
                else MarketQuarter.build(chunk,market,city.floor,palette);
            }else placeCoherent(chunk,city,lot,u,v,edge,gate,true,revision,region.getSeed());
        }
        else if(architecture(city)&&lot.use()==CityFirstLayout.Use.HOME){
            if(familyHomesteads(city))FamilyHomestead.build(chunk,city.floor,lot,region.getSeed(),revision>=FamilyHomestead.COURTYARD_REVISION);
            else ResidentialArchitecture.build(chunk,city.floor,lot,region.getSeed(),DenseTownFabric.rows(u,v,lot,revision),secureArchitecture(city));
        }
        else if(revision>=12&&DenseTownFabric.rows(u,v,lot,revision))
            DenseTownFabric.build(chunk,city.floor,CityFirstLayout.profile(city.faction).palette(),lot,region.getSeed(),revision>=25);
        else placeCoherent(chunk,city,lot,u,v,edge,gate,true,revision,region.getSeed());
        if(secureArchitecture(city))ArchitectureChecks.check(chunk,city.floor,lot,DenseTownFabric.rows(u,v,lot,revision),familyHomesteads(city));
        Heightmap.primeHeightmaps(chunk,EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
    }
    private boolean familyHomesteads(City city){return revision>=FamilyHomestead.REVISION&&architecture(city);}
    private boolean renovatedInn(City city){return revision>=TimberInn.REBUILD_REVISION&&architecture(city);}
    private boolean districtArchitecture(City city){return revision>=CivicArchitecture.DISTRICT_REVISION&&architecture(city);}
    private boolean secureArchitecture(City city){return revision>=ArchitectureChecks.REVISION&&architecture(city);}
    private boolean architecture(City city){return revision>=ResidentialArchitecture.REVISION&&"realm_001".equals(city.town);}
    private void blendClaimTerrain(WorldGenRegion region,RandomState rng,ChunkAccess chunk,City city,boolean garden){
        var pos=chunk.getPos();var claim=city.claim;
        int minX=claim.minX()*16,maxX=(claim.maxX()+1)*16-1;
        int minZ=claim.minZ()*16,maxZ=(claim.maxZ()+1)*16-1;
        int centerX=city.x*16+7,centerZ=city.z*16+7;
        var pads=new ArrayList<ChunkPos>();
        if(garden)for(int dz=-2;dz<=2;dz++)for(int dx=-2;dx<=2;dx++){
            int cx=pos.x+dx,cz=pos.z+dz;
            if(claim.owns(cx,cz)&&ClaimCityLayout.parcel(claim,cx,cz,region.getSeed(),city.faction,revision).use()!=CityFirstLayout.Use.GARDEN)
                pads.add(new ChunkPos(cx,cz));
        }
        int wall=0, sign=0;boolean alongX=false;
        if(!garden){
            int xGap=ClaimTerrainBlend.gap(pos.x,claim.minX(),claim.maxX()),zGap=ClaimTerrainBlend.gap(pos.z,claim.minZ(),claim.maxZ());
            if(xGap>0&&Math.abs(pos.z-city.z)<=2){alongX=true;sign=pos.x<claim.minX()?-1:1;wall=sign<0?minX:maxX;}
            else if(zGap>0&&Math.abs(pos.x-city.x)<=2){sign=pos.z<claim.minZ()?-1:1;wall=sign<0?minZ:maxZ;}
        }
        int end=sign==0?city.floor:Math.max(getSeaLevel()+1,getBaseHeight(alongX?wall+sign*48:centerX,
            alongX?centerZ:wall+sign*48,Heightmap.Types.WORLD_SURFACE_WG,chunk,rng)-1);
        boolean pavedChunk=!garden&&ClaimCityLayout.approach(claim,pos.x,pos.z)!=0;
        for(int z=0;z<16;z++)for(int x=0;x<16;x++){
            int wx=pos.getMinBlockX()+x,wz=pos.getMinBlockZ()+z;
            int top=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z),target=top,run=0;boolean pave=false;
            if(garden){
                int gap=99;
                for(var p:pads)gap=Math.min(gap,ClaimTerrainBlend.gap(wx,p.getMinBlockX(),p.getMaxBlockX())+
                    ClaimTerrainBlend.gap(wz,p.getMinBlockZ(),p.getMaxBlockZ()));
                if(gap<=24)target=ClaimTerrainBlend.garden(top,city.floor,gap);
            }else{
                int gap=Math.max(ClaimTerrainBlend.gap(wx,minX,maxX),ClaimTerrainBlend.gap(wz,minZ,maxZ));
                target=ClaimTerrainBlend.soften(top,city.floor,gap,ClaimTerrainBlend.EDGE_BLEND);
                if(sign!=0){
                    run=Math.abs((alongX?wx:wz)-wall);
                    int lateral=Math.abs((alongX?wz:wx)-(alongX?centerZ:centerX));
                    pave=pavedChunk&&run<=32&&lateral<=5;
                    double mix=ClaimTerrainBlend.weight(Math.max(0,lateral-5),24)*
                        ClaimTerrainBlend.weight(Math.max(0,run-32),32);
                    int road=ClaimTerrainBlend.driveway(city.floor,end,run);
                    target=(int)Math.round(target+(road-target)*mix);
                }
            }
            if(pave||target!=top){
                target=Math.clamp(target,chunk.getMinBuildHeight()+12,chunk.getMaxBuildHeight()-20);
                grade(chunk,wx,wz,top,target,false);
                capVoid(chunk,wx,wz,target);
                if(pave) {
                    int lateral=Math.abs((alongX?wz:wx)-(alongX?centerZ:centerX));
                    put(chunk,wx,target,wz,revision>=ChunmingStreetFinish.REVISION&&architecture(city)
                        ?ChunmingStreetFinish.gateApproach(region.getSeed(),wx,wz,run,lateral)
                        :run<=12?stone(CityFirstLayout.profile(city.faction).palette()):Blocks.COARSE_DIRT);
                }
            }
        }
        Heightmap.primeHeightmaps(chunk,EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
        if(garden&&revision>=17)layHillsideTrail(region.getSeed(),chunk,city);
    }
    private static void layHillsideTrail(long seed,ChunkAccess chunk,City city){
        var pos=chunk.getPos();var claim=city.claim;
        if(ClaimCityLayout.edge(claim,pos.x,pos.z)!=0)return;
        int[] sides={ClaimCityLayout.WEST,ClaimCityLayout.EAST,ClaimCityLayout.NORTH,ClaimCityLayout.SOUTH};
        long salt=ClaimCityLayout.style(seed,pos.x,pos.z,city.faction);
        for(int i=0;i<sides.length;i++){
            int face=sides[(i+(int)(salt&3))&3];
            int dx=face==ClaimCityLayout.WEST?-1:face==ClaimCityLayout.EAST?1:0;
            int dz=face==ClaimCityLayout.NORTH?-1:face==ClaimCityLayout.SOUTH?1:0;
            if(!ClaimCityLayout.street(claim,pos.x+dx,pos.z+dz,seed,city.faction,17))continue;
            var trail=HillsideFootpath.trace(face,city.floor,6+(int)(salt>>>4&3),(x,z)->{
                int h=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z);
                int wx=pos.getMinBlockX()+x,wz=pos.getMinBlockZ()+z;
                var ground=chunk.getBlockState(new BlockPos(wx,h,wz));
                return ground.getFluidState().isEmpty()&&!ground.isAir()?h:HillsideFootpath.INVALID;
            });
            if(trail.isEmpty())continue;
            for(var step:trail){
                int wx=pos.getMinBlockX()+step.x(),wz=pos.getMinBlockZ()+step.z();
                int old=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,step.x(),step.z());
                if(old!=step.y())grade(chunk,wx,wz,old,step.y(),false);
                put(chunk,wx,step.y(),wz,((wx+wz)&3)==0?Blocks.GRAVEL:Blocks.COARSE_DIRT);
            }
            var foot=trail.getFirst();
            int lx=foot.x()+Math.abs(dz),lz=foot.z()+Math.abs(dx);
            int h=chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG,lx,lz);
            if(Math.abs(h-foot.y())<=1&&trail.stream().noneMatch(p->p.x()==lx&&p.z()==lz)){
                var post=new BlockPos(pos.getMinBlockX()+lx,h+1,pos.getMinBlockZ()+lz);
                if(chunk.getBlockState(post).isAir()&&chunk.getBlockState(post.above()).isAir()&&
                   chunk.getBlockState(post.below()).getFluidState().isEmpty()){
                    put(chunk,post.getX(),h+1,post.getZ(),Blocks.COBBLESTONE_WALL);
                    put(chunk,post.getX(),h+2,post.getZ(),Blocks.LANTERN);
                }
            }
            Heightmap.primeHeightmaps(chunk,EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
            return;
        }
    }
    private static void capVoid(ChunkAccess c,int x,int z,int floor){
        var p=new BlockPos.MutableBlockPos();
        for(int y=floor-1;y>=floor-7;y--){
            var b=c.getBlockState(p.set(x,y,z));
            if(b.isAir()||!b.getFluidState().isEmpty())put(c,x,y,z,y>=floor-3?Blocks.DIRT:Blocks.STONE);
        }
    }
    @Override public void applyCarvers(WorldGenRegion region,long seed,RandomState rng,BiomeManager biomes,
            StructureManager structures,ChunkAccess chunk,GenerationStep.Carving step){
        var nearby=revision>=3?atlas(seed).chunks.get(chunk.getPos().toLong()):null;
        if(!reserved(seed,chunk.getPos())&&(nearby==null||outsideDistance(nearby.claim,chunk.getPos().x,chunk.getPos().z)>2))super.applyCarvers(region,seed,rng,biomes,structures,chunk,step);
    }
    @Override public void applyBiomeDecoration(WorldGenLevel region,ChunkAccess chunk,StructureManager structures){
        if(!reserved(region.getSeed(),chunk.getPos()))super.applyBiomeDecoration(region,chunk,structures);
    }
    private static void grade(ChunkAccess chunk,int x,int z,int top,int floor,boolean city){
        floor=Math.max(chunk.getMinBuildHeight()+8,Math.min(chunk.getMaxBuildHeight()-20,floor));
        if(top<floor){
            int base=top;
            var p=new BlockPos.MutableBlockPos();
            while(base>chunk.getMinBuildHeight()+5){
                var b=chunk.getBlockState(p.set(x,base,z));
                if(!b.isAir()&&b.getFluidState().isEmpty())break;
                base--;
            }
            for(int y=base+1;y<floor;y++)put(chunk,x,y,z,y<floor-4?Blocks.STONE:Blocks.DIRT);
        }
        for(int y=floor+1;y<=top;y++)put(chunk,x,y,z,Blocks.AIR);
        put(chunk,x,floor,z,Blocks.GRASS_BLOCK);
        if(city)for(int y=floor-3;y<floor;y++)put(chunk,x,y,z,Blocks.DIRT);
    }
    private static void put(ChunkAccess c,int x,int y,int z,Block b){put(c,x,y,z,b.defaultBlockState());}
    private static void put(ChunkAccess c,int x,int y,int z,BlockState b){c.setBlockState(new BlockPos(x,y,z),b,false);}
    private static Block stone(int faction){
        return switch(faction){case 1->Blocks.TUFF_BRICKS;case 2->Blocks.POLISHED_ANDESITE;
            case 3->Blocks.DEEPSLATE_BRICKS;case 4->Blocks.MUD_BRICKS;default->Blocks.STONE_BRICKS;};
    }
    private static void place(ChunkAccess c,City a,CityFirstLayout.Parcel lot,int u,int v){
        int edge=(u==-R?1:0)|(u==R?2:0)|(v==-R?4:0)|(v==R?8:0);
        placeCoherent(c,a,lot,u,v,edge,lot.use()==CityFirstLayout.Use.STREET?edge:0,false,1,0L);
    }
    private static void placeCoherent(ChunkAccess c,City a,CityFirstLayout.Parcel lot,int u,int v,int sides,int gate,boolean full,int revision,long seed){
        int x0=c.getPos().getMinBlockX(),z0=c.getPos().getMinBlockZ(),y=a.floor;
        var profile=CityFirstLayout.profile(a.faction);
        Block stone=stone(profile.palette());
        Block wood=switch(profile.palette()){case 1->Blocks.SPRUCE_PLANKS;case 2->Blocks.CHERRY_PLANKS;
            case 3->Blocks.DARK_OAK_PLANKS;case 4->Blocks.MANGROVE_PLANKS;default->Blocks.OAK_PLANKS;};
        var use=lot.use();
        boolean cross=u==0&&v==0;
        boolean edge=sides!=0;
        if(revision>=5&&edge){
            for(int face:new int[]{1,2,4,8})
                if((sides&face)!=0)curtain(c,a,face,gate,seed,profile.palette(),revision);
        }
        if(revision>=4&&edge){
            int face=ClaimCityLayout.monumentalFace(a.claim,c.getPos().x,c.getPos().z);
            if(face!=0)gatehouse(c,a,face,gate,stone,wood,revision,seed);
        }
        if(revision<5&&(use==CityFirstLayout.Use.WALL||use==CityFirstLayout.Use.STREET&&edge)){
            for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                int wall=((sides&1)!=0&&x<=2?1:0)|((sides&2)!=0&&x>=13?2:0)|
                    ((sides&4)!=0&&z<=2?4:0)|((sides&8)!=0&&z>=13?8:0);
                boolean opening=(wall&gate&3)!=0&&z>=2&&z<=12||(wall&gate&12)!=0&&x>=2&&x<=12;
                if(wall==0||revision>=4&&opening)continue;
                int heart=Integer.bitCount(sides)>1?10:7;
                for(int h=1;h<=heart;h++)if(!opening||h>=6)
                    if(h<heart||((x+z)&2)==0)put(c,x0+x,y+h,z0+z,stone);
            }
        }
        if(revision>=8&&(use==CityFirstLayout.Use.STREET||use==CityFirstLayout.Use.SQUARE)){
            layStreets(c,a,seed,profile.palette(),gate,cross,revision);
            return;
        }
        if(use==CityFirstLayout.Use.STREET||use==CityFirstLayout.Use.SQUARE){
            for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                boolean surface=full?(cross||edge&&((gate&12)!=0&&x>=2&&x<=12||(gate&3)!=0&&z>=2&&z<=12)
                    ||!edge&&(revision>=4||ClaimCityLayout.vertical(u,v,a.faction)||ClaimCityLayout.horizontal(u,v,a.faction))):
                    cross||((u==0||Math.abs(u)==2&&!edge)&&x>=2&&x<=12)
                    ||(v==0&&z>=2&&z<=12);
                boolean approach=!edge&&((u==0||Math.abs(u)==2)&&z>=7&&z<=9||v==0&&x>=7&&x<=9);
                if(surface||approach)put(c,x0+x,y,z0+z,stone);
            }
            return;
        }
        if(use==CityFirstLayout.Use.WALL)return;
        if(use==CityFirstLayout.Use.GARDEN){
            for(int q=3;q<=12;q+=3)put(c,x0+q,y+1,z0+8,(q%2==0)?Blocks.OXEYE_DAISY:Blocks.POPPY);
            return;
        }
        boolean home=use==CityFirstLayout.Use.HOME;
        long style=ClaimCityLayout.style(seed,c.getPos().x,c.getPos().z,a.faction);
        int inset=home?profile.homeInset():2;
        int lo=revision>=4&&home?Math.max(1,inset-1+(int)Math.floorMod(style,3L)):inset;
        int hi=revision>=4&&home?Math.max(11,15-inset+(int)(style>>>5&3)-1):15-lo;
        int front=revision>=4&&home?Math.max(1,inset-1+(int)Math.floorMod(style>>>8,3L)):lo;
        int back=revision>=4&&home?Math.max(11,15-inset+(int)(style>>>11&3)-1):hi;
        boolean roofAcross=revision>=4&&home&&(style&32768)!=0;
        int h=use==CityFirstLayout.Use.HALL?7:use==CityFirstLayout.Use.MARKET?4:profile.minWall()+Math.floorMod(u*17+v*11+a.faction,profile.wallVariants());
        if(revision>=4&&home)h=revision>=25?((style&2)==0?8:5):4+(int)(style>>>16&7);
        int dx=lot.faceX(),dz=lot.faceZ();
        int houseStyle=(int)Math.floorMod(style>>>21,5L);
        Block roof=revision>=8&&home?switch(houseStyle){
            case 0->Blocks.DARK_OAK_PLANKS;case 1->Blocks.TERRACOTTA;
            case 2->Blocks.BRICKS;case 3->Blocks.SPRUCE_PLANKS;default->stone;
        }:stone;
        Block beam=profile.palette()==1||profile.palette()==3?Blocks.STRIPPED_SPRUCE_WOOD:Blocks.STRIPPED_DARK_OAK_WOOD;
        Block infill=houseStyle==1||houseStyle==2?Blocks.CALCITE:wood;
        for(int z=0;z<16;z++)for(int x=0;x<16;x++){
            boolean bx=x>=lo&&x<=hi&&z>=front&&z<=back;
            boolean hallway=dx<0&&x<=lo&&Math.abs(z-8)<=1||dx>0&&x>=hi&&Math.abs(z-8)<=1||
                dz<0&&z<=front&&Math.abs(x-8)<=1||dz>0&&z>=back&&Math.abs(x-8)<=1;
            if(hallway)put(c,x0+x,y,z0+z,stone);
            if(!bx){
                if(revision>=8&&home&&!hallway&&x>=1&&x<=14&&z>=1&&z<=14){
                    boolean yard=dx<0?x<lo:dx>0?x>hi:dz<0?z<front:z>back;
                    if(yard&&Math.floorMod(style+x*19+z*31,13)==0)
                        put(c,x0+x,y+1,z0+z,houseStyle==2?Blocks.FERN:Blocks.POPPY);
                }
                continue;
            }
            put(c,x0+x,y,z0+z,wood);
            boolean wall=x==lo||x==hi||z==front||z==back;
            if(wall)for(int k=1;k<=h;k++){
                if(hallway&&use!=CityFirstLayout.Use.HOME&&k<=3)continue;
                if(hallway&&use==CityFirstLayout.Use.HOME&&(dx==0?x==8:z==8)&&k<=2)continue;
                boolean pane=k>=2&&k<=3&&((x+z)%4==0)&&x!=z&&x+z!=lo+hi;
                if(home&&revision>=25){
                    boolean gableFace=z==front||z==back;
                    boolean primary=dx<0?x==lo:dx>0?x==hi:dz<0?z==front:z==back;
                    boolean visibleEnd=dx!=0?x==lo||x==hi:z==front||z==back;
                    int bayPos=gableFace?x:z,left=gableFace?lo:front,right=gableFace?hi:back;
                    int mid=(left+right)/2;
                    boolean structural=bayPos==left||bayPos==right||k==h||k==4;
                    boolean bay=visibleEnd?Math.abs(bayPos-mid)==2:Math.abs(bayPos-mid)==2&&(style&1)==0;
                    boolean paneBand=k==2||!visibleEnd&&k==3||h>=8&&(k==6||k==7);
                    boolean glass=!structural&&bay&&paneBand&&!(primary&&bayPos==8&&k<=2);
                    boolean trim=!structural&&bay&&(k==1||h>=8&&k==5);
                    Block facing=houseStyle==1?Blocks.CALCITE:houseStyle==2?Blocks.SMOOTH_SANDSTONE:
                        houseStyle==3?Blocks.WHITE_TERRACOTTA:infill;
                    if(glass){
                        put(c,x0+x,y+k,z0+z,DenseTownFabric.pane(gableFace));
                    }else put(c,x0+x,y+k,z0+z,structural?beam:k==1?stone:trim?Blocks.CHISELED_STONE_BRICKS:facing);
                    continue;
                }
                boolean frame=revision>=8&&home&&(((x==lo||x==hi)&&(z==front||z==back))||k==h||h>=8&&k==5);
                Block facing=revision>=8&&home?infill:wood;
                put(c,x0+x,y+k,z0+z,frame?beam:pane?Blocks.GLASS:k==1?stone:facing);
            }
            int pitch=(roofAcross?Math.min(z-front,back-z):Math.min(x-lo,hi-x))/profile.roofDivisor();
            for(int k=h+1;k<=h+1+pitch;k++)
                if(k==h+1+pitch||(roofAcross?x==lo||x==hi:z==front||z==back)){
                    if(home&&revision>=25&&k==h+1+pitch){
                        boolean neg=roofAcross?z<(front+back)/2:x<(lo+hi)/2;
                        var tile=switch(houseStyle){case 0->Blocks.DARK_OAK_STAIRS;case 1,2->Blocks.BRICK_STAIRS;
                            case 3->Blocks.SPRUCE_STAIRS;default->Blocks.DEEPSLATE_TILE_STAIRS;};
                        Direction dir=roofAcross?(neg?Direction.SOUTH:Direction.NORTH):(neg?Direction.EAST:Direction.WEST);
                        put(c,x0+x,y+k,z0+z,tile.defaultBlockState().setValue(StairBlock.FACING,dir));
                    }else put(c,x0+x,y+k,z0+z,home&&revision>=25?infill:roof);
                }
        }
        if(use==CityFirstLayout.Use.HOME){
            var facing=dx<0?Direction.WEST:dx>0?Direction.EAST:dz<0?Direction.NORTH:Direction.SOUTH;
            var door=switch(profile.palette()){case 1->Blocks.SPRUCE_DOOR;case 2->Blocks.CHERRY_DOOR;
                case 3->Blocks.DARK_OAK_DOOR;case 4->Blocks.MANGROVE_DOOR;default->Blocks.OAK_DOOR;};
            int doorX=dx<0?lo:dx>0?hi:8,doorZ=dz<0?front:dz>0?back:8;
            var state=door.defaultBlockState().setValue(DoorBlock.FACING,facing);
            put(c,x0+doorX,y+1,z0+doorZ,state);
            put(c,x0+doorX,y+2,z0+doorZ,state.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));
            var bed=switch(profile.palette()){case 1->Blocks.GRAY_BED;case 2->Blocks.PURPLE_BED;
                case 3->Blocks.BLACK_BED;case 4->Blocks.ORANGE_BED;default->Blocks.RED_BED;};
            var head=homeBed(x0,y,z0,profile);
            var foot=head.north();
            var bedState=bed.defaultBlockState().setValue(BedBlock.FACING,Direction.SOUTH);
            put(c,foot.getX(),foot.getY(),foot.getZ(),bedState);
            put(c,head.getX(),head.getY(),head.getZ(),bedState.setValue(BedBlock.PART,BedPart.HEAD));
            deferBlockEntity(c,foot);deferBlockEntity(c,head);
        }
        if(use==CityFirstLayout.Use.HALL){
            var pair=desks(x0,y,z0);
            for(var p:List.of(pair.squad(),pair.property())){
                put(c,p.getX(),p.getY()-1,p.getZ(),wood);
                put(c,p.getX(),p.getY(),p.getZ(),Blocks.LECTERN);
                deferBlockEntity(c,p);
            }
        }
    }
    private static void layStreets(ChunkAccess c,City city,long seed,int palette,int gate,boolean square,int revision){
        var p=c.getPos();
        byte[] mask=OrganicStreetSurface.paint(city.claim,p.x,p.z,seed,city.faction,gate,square,revision);
        for(int z=0;z<16;z++)for(int x=0;x<16;x++){
            int type=mask[z*16+x];
            if(type==0)continue;
            long s=ClaimCityLayout.style(seed,p.getMinBlockX()+x,p.getMinBlockZ()+z,palette);
            Block material=revision>=ChunmingStreetFinish.REVISION&&"realm_001".equals(city.town)
                ?ChunmingStreetFinish.paving(seed,p.getMinBlockX()+x,p.getMinBlockZ()+z,type,ChunmingStreetFinish.verge(mask,x,z),square)
                :switch(type){
                case 4->(s&15)==0?masonry(palette,3):stone(palette);
                case 3->revision>=17?((s&7)==0?Blocks.ANDESITE:Blocks.COBBLESTONE):
                    (s&15)==0?masonry(palette,3):stone(palette);
                case 2->revision<9?((s&7)<3?Blocks.GRAVEL:(s&7)==3?Blocks.COBBLESTONE:Blocks.COARSE_DIRT):
                    revision>=17?((s&7)==0?Blocks.GRAVEL:Blocks.PACKED_MUD):
                    (s&31)==0?Blocks.GRAVEL:Blocks.COARSE_DIRT;
                default->(s&7)==0?Blocks.GRAVEL:Blocks.COARSE_DIRT;
            };
            put(c,p.getMinBlockX()+x,city.floor,p.getMinBlockZ()+z,material);
        }
        if(revision>=17)for(var lamp:RoadLighting.posts(mask,ClaimCityLayout.style(seed,p.x,p.z,palette))){
            int x=p.getMinBlockX()+lamp.x(),z=p.getMinBlockZ()+lamp.z(),y=city.floor;
            if(!c.getBlockState(new BlockPos(x,y+1,z)).isAir()
               ||!c.getBlockState(new BlockPos(x,y+2,z)).isAir())continue;
            put(c,x,y,z,stone(palette));
            put(c,x,y+1,z,Blocks.STONE_BRICK_WALL);
            int t=lamp.rank()>=3?3:2;
            for(int i=2;i<=t;i++)put(c,x,y+i,z,Blocks.SPRUCE_FENCE);
            put(c,x,y+t+1,z,Blocks.LANTERN);
        }
    }
    private static Block masonry(int palette,int course){
        return switch(palette){
            case 1->switch(course){case 1->Blocks.CRACKED_DEEPSLATE_BRICKS;case 2->Blocks.TUFF;
                case 3->Blocks.POLISHED_ANDESITE;case 4->Blocks.COBBLED_DEEPSLATE;default->Blocks.DEEPSLATE_BRICKS;};
            case 2->switch(course){case 1->Blocks.CHISELED_STONE_BRICKS;case 2->Blocks.MOSSY_STONE_BRICKS;
                case 3->Blocks.POLISHED_DIORITE;case 4->Blocks.DIORITE;default->Blocks.STONE_BRICKS;};
            case 3->switch(course){case 1->Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS;case 2->Blocks.BASALT;
                case 3->Blocks.POLISHED_BLACKSTONE;case 4->Blocks.COBBLED_DEEPSLATE;default->Blocks.POLISHED_BLACKSTONE_BRICKS;};
            case 4->switch(course){case 1->Blocks.TUFF_BRICKS;case 2->Blocks.MOSSY_COBBLESTONE;
                case 3->Blocks.POLISHED_TUFF;case 4->Blocks.TUFF;default->Blocks.STONE_BRICKS;};
            default->switch(course){case 1->Blocks.CRACKED_STONE_BRICKS;case 2->Blocks.MOSSY_STONE_BRICKS;
                case 3->Blocks.POLISHED_ANDESITE;case 4->Blocks.COBBLESTONE;default->Blocks.STONE_BRICKS;};
        };
    }
    private static void curtain(ChunkAccess chunk,City city,int face,int gate,long seed,int palette,int revision){
        var pos=chunk.getPos();
        boolean alongX=(face&12)!=0,reverse=(face&10)!=0;
        int start=alongX?pos.getMinBlockX():pos.getMinBlockZ();
        int center=(alongX?city.x:city.z)*16+7;
        long seam=ClaimCityLayout.style(seed,city.x,city.z,face);
        int size=city.claim.size();
        for(int u=0;u<16;u++){
            if((gate&face)!=0&&u>=2&&u<=12)continue;
            int along=start+u;
            int rise=MedievalCurtain.height(seam,along,size);
            int dist=MedievalCurtain.towerDistance(seam,along,along-center);
            int pier=Math.floorMod(along+(int)(seam&7),13);
            boolean tower=dist<=5;
            int towerRise=tower?rise+8+(dist<=3?3:0):rise;
            for(int depth=0;depth<=11;depth++){
                int xd=reverse?15-depth:depth;
                int x=alongX?u:xd,z=alongX?xd:u;
                for(int h=1;h<=towerRise+2;h++){
                    boolean buttress=(pier<=1&&Math.abs(along-center)>25);
                    int outside=h<=4||buttress&&h<=rise-5||h==rise-4||revision>=6&&h==rise?0:1;
                    int inside=h<=4||buttress&&h<=rise-6?7:6;
                    boolean body=depth>=outside&&depth<=inside&&h<=rise;
                    boolean towerBody=tower&&h<=towerRise&&depth<=(dist<=3?11:9);
                    boolean tooth=(Math.floorMod(along,5)<3);
                    boolean merlon=h>rise&&h<=rise+2&&(depth==0||depth==6)&&tooth&&!tower;
                    boolean towerMerlon=tower&&(h>towerRise)&&tooth&&(depth==0||depth==(dist<=3?11:9));
                    if(!(body||towerBody||merlon||towerMerlon))continue;
                    boolean narrowSlit=tower&&dist==0&&(depth<=3||depth>=8)&&
                        (h==rise-6||h==rise-5||h==towerRise-6||h==towerRise-5);
                    if(narrowSlit)continue;
                    int course=h==rise-4||h==rise||tower&&h==towerRise-3?3:
                        MedievalCurtain.course(seam,along,h,depth);
                    put(chunk,pos.getMinBlockX()+x,city.floor+h,pos.getMinBlockZ()+z,masonry(palette,course));
                }
            }
        }
    }
    private static void gatehouse(ChunkAccess c,City city,int face,int gate,Block stone,Block wood,int revision,long seed){
        if(revision>=7){pointedGatehouse(c,city,face,gate,seed,revision>=ResidentialArchitecture.REVISION&&"realm_001".equals(city.town));return;}
        var pos=c.getPos();
        boolean acrossX=(face&12)!=0,reverse=(face&(ClaimCityLayout.EAST|ClaimCityLayout.SOUTH))!=0;
        int offset=acrossX?pos.x-city.x:pos.z-city.z;
        int size=city.claim.size();
        int tower=size>=400?43:size>=220?34:27;
        int crown=tower-9;
        int opening=tower/2-2;
        for(int z=0;z<16;z++)for(int x=0;x<16;x++){
            int depth=acrossX?z:x;if(reverse)depth=15-depth;
            if(depth>12)continue;
            int lateral=offset*16+(acrossX?x:z)-7, dist=Math.abs(lateral);
            if(dist>19||(dist>15&&depth>=10))continue;
            boolean pylon=dist>=8&&dist<=17;
            int height=pylon?tower-Math.max(0,dist-14):Math.min(crown,crown-2+(dist>=3?2:0));
            if(dist>=18)height=tower-12;
            int clear=gate!=0&&dist<=5?opening-Math.max(0,dist-2):0;
            for(int h=clear+1;h<=height;h++){
                if(h==height&&((depth+dist)&3)==2)continue;
                if(pylon&&depth>=3&&depth<=9&&dist>=10&&dist<=14&&h>=7&&h<height-5&&h%7!=0)continue;
                boolean slit=pylon&&(depth==0||depth==12)&&dist==12&&h>=12&&h<height-5&&(h%8==3||h%8==4);
                if(slit)continue;
                Block material=h==height-3||h==opening+1?Blocks.POLISHED_ANDESITE:
                    h>height-5&&dist%5==0&&depth==0?wood:stone;
                if(revision>=5&&!(h>height-5&&dist%5==0&&depth==0)){
                    int course=h==height-3||h==opening+1||clear>0&&h==clear+1?3:
                        MedievalCurtain.course(seed+face*263L,lateral,h,depth);
                    material=masonry(CityFirstLayout.profile(city.faction).palette(),course);
                }
                put(c,pos.getMinBlockX()+x,city.floor+h,pos.getMinBlockZ()+z,material);
            }
        }
    }
    /** Thick, pointed spring arch with a keep on one side and an open fighting tower on the other. */
    private static void pointedGatehouse(ChunkAccess c,City city,int face,int gate,long seed,boolean detailed){
        var pos=c.getPos();
        boolean acrossX=(face&12)!=0,reverse=(face&10)!=0;
        int offset=acrossX?pos.x-city.x:pos.z-city.z;
        int size=city.claim.size(), keep=size>=400?40:size>=220?32:28;
        int palette=CityFirstLayout.profile(city.faction).palette();
        int spring=size>=400?16:size>=220?14:12, apex=spring+10;
        Block trim=masonry(palette,3);
        Block field=switch(palette){case 1->Blocks.ORANGE_TERRACOTTA;case 2->Blocks.MAGENTA_TERRACOTTA;
            case 3->Blocks.PURPLE_TERRACOTTA;case 4->Blocks.RED_TERRACOTTA;default->Blocks.GREEN_TERRACOTTA;};
        Block mark=switch(palette){case 1->Blocks.WAXED_CUT_COPPER;case 2->Blocks.AMETHYST_BLOCK;
            case 3->Blocks.GOLD_BLOCK;case 4->Blocks.YELLOW_TERRACOTTA;default->Blocks.EMERALD_BLOCK;};
        Direction right=acrossX?Direction.EAST:Direction.SOUTH;
        for(int z=0;z<16;z++)for(int x=0;x<16;x++){
            int depth=acrossX?z:x;if(reverse)depth=15-depth;
            int lateral=offset*16+(acrossX?x:z)-7,dist=Math.abs(lateral);
            int wx=pos.getMinBlockX()+x,wz=pos.getMinBlockZ()+z;
            if(dist>21||depth>14)continue;
            boolean roofSide=lateral<0;
            int centerDist=Math.abs(dist-14);
            boolean tower=centerDist<=5;
            int clear=gate!=0&&dist<=5?apex-2*dist:0;
            int towerTop=keep-(roofSide?3:0);
            int crown=Math.max(keep-4,apex+10);
            int max=tower?towerTop:crown;
            long key=seed+face*263L;
            for(int h=clear+1;h<=max;h++){
                boolean plinth=h<=5&&centerDist<=7&&depth<=13;
                boolean buttress=centerDist<=7&&(depth<=1||depth>=11&&depth<=13)&&h<=keep-11
                    &&(centerDist>=4||h<=8);
                boolean body=dist<=9&&depth<=12;
                boolean shaft=tower&&depth>=1&&depth<=12;
                boolean lip=tower&&depth<=13&&h>=towerTop-3;
                boolean ribs=dist==10&&depth<=12&&h<=crown-3;
                boolean wallJoint=dist>=19&&depth<=6&&h<=crown-9;
                if(!(plinth||buttress||body||shaft||lip||ribs||wallJoint))continue;
                boolean slit=tower&&centerDist==0&&(depth==1||depth==12)&&h>=10&&h<towerTop-3&&h%10>=3&&h%10<=5;
                if(slit)continue;
                if(!tower&&!roofSide&&h==crown&&depth==0&&lateral%4==1)continue;
                int course=(h==5||h==crown-3||tower&&h==towerTop-3||clear>0&&h<=clear+2)?3:
                    MedievalCurtain.course(key,lateral,h,depth);
                Block faceStone=masonry(palette,course);
                if(detailed&&dist>=7&&(depth<=1||depth==12||depth==13)){
                    if(h==6||h==towerTop-2&&tower)faceStone=Blocks.POLISHED_TUFF;
                    if(tower&&centerDist>=3&&(h==12||h==24))faceStone=Blocks.CHISELED_TUFF_BRICKS;
                    if(tower&&centerDist>=4&&h>6&&h<18)faceStone=Blocks.TUFF_BRICKS;
                }
                put(c,wx,city.floor+h,wz,faceStone);
            }
            if(gate!=0&&dist>=1&&dist<=5&&(depth==0||depth==12)){
                Direction in=lateral<0?right:right.getOpposite();
                var arch=Blocks.STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,in)
                    .setValue(StairBlock.HALF,net.minecraft.world.level.block.state.properties.Half.TOP);
                put(c,wx,city.floor+clear+1,wz,arch);
            }
            if(gate!=0&&dist<=3&&depth==0){
                for(int r=0;r<7;r++){
                    int width=r==0||r==6?1:r==1||r==5?2:3;
                    if(dist>width)continue;
                    Block tile=dist==width||r==0||r==6?trim:dist+Math.abs(r-3)<=2?mark:field;
                    put(c,wx,city.floor+apex+4+r,wz,tile);
                }
            }
            if(dist==8&&(depth==0||depth==12)){
                int h=spring+1;
                var lantern=Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true);
                put(c,wx,city.floor+h+1,wz,trim);
                put(c,wx,city.floor+h,wz,lantern);
                put(c,wx,city.floor+h-1,wz,Blocks.AIR);
            }
            if(roofSide&&centerDist<=6&&depth<=13){
                int up=towerTop+1+2*(6-centerDist);
                Direction towardRidge=dist>14?right:right.getOpposite();
                var shingle=Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,towardRidge);
                if(depth==0||depth==13)for(int h=towerTop+1;h<up;h++)
                    put(c,wx,city.floor+h,wz,h%6==0?Blocks.STRIPPED_DARK_OAK_WOOD:Blocks.SPRUCE_PLANKS);
                put(c,wx,city.floor+up-1,wz,Blocks.DARK_OAK_PLANKS);
                if(centerDist==0)put(c,wx,city.floor+up,wz,Blocks.DARK_OAK_SLAB);
                else put(c,wx,city.floor+up,wz,shingle);
            }else if(tower&&depth<=13&&(depth<=1||depth>=12||centerDist>=4)&&Math.floorMod(lateral+depth,5)<3){
                put(c,wx,city.floor+towerTop+1,wz,trim);
                put(c,wx,city.floor+towerTop+2,wz,trim);
            }
        }
    }
    /** Mirrors WorldGenRegion's deferred block entity marker for newly generated protochunks. */
    private static void deferBlockEntity(ChunkAccess c,BlockPos p){
        var n=new CompoundTag();n.putString("id","DUMMY");
        n.putInt("x",p.getX());n.putInt("y",p.getY());n.putInt("z",p.getZ());c.setBlockEntityNbt(n);
    }

}
