package dev.realwalkers.worldgen;

import com.mojang.serialization.MapCodec;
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
        NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(CityFirstGenerator::generatorSettings)
    ).apply(i,CityFirstGenerator::new));
    private static final int REACH=R+5;
    private volatile Atlas known;
    private record Atlas(long seed,List<City> ordered,Map<String,City> towns,Map<Long,City> chunks){}
    private record City(String town,int x,int z,int floor,int faction){}
    public record CivicDesks(BlockPos squad,BlockPos property){}
    public CityFirstGenerator(BiomeSource source,Holder<NoiseGeneratorSettings> noise){super(source,noise);}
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
            var city=new City(c.id(),c.centerX()>>4,c.centerZ()>>4,y,n);
            out.add(city);towns.put(city.town,city);
            for(int dz=-REACH;dz<=REACH;dz++)for(int dx=-REACH;dx<=REACH;dx++){
                if(!c.owns(city.x+dx,city.z+dz))throw new IllegalStateException("Site exceeds claim: "+city.town);
                if(chunks.putIfAbsent(ChunkPos.asLong(city.x+dx,city.z+dz),city)!=null)
                    throw new IllegalStateException("Overlapping city pads: "+city.town);
            }
        }
        return known=new Atlas(seed,List.copyOf(out),Map.copyOf(towns),Map.copyOf(chunks));
    }
    public boolean reserved(long seed,ChunkPos pos){
        var a=near(seed,pos,R+4);
        return a!=null&&(Math.max(Math.abs(pos.x-a.x),Math.abs(pos.z-a.z))<=R+1||
            CityFirstLayout.apronChunk(pos.x-a.x,pos.z-a.z,1));
    }
    public Optional<CivicDesks> civicDesks(long seed,String town){
        return Optional.ofNullable(atlas(seed).towns.get(town))
            .map(c->desks((c.x+1)*16,c.floor,(c.z+1)*16));
    }
    public List<BlockPos> homeBeds(long seed,String town){
        var city=atlas(seed).towns.get(town);
        if(city==null)return List.of();
        var beds=new ArrayList<BlockPos>();
        for(int v=-R+1;v<R;v++)for(int u=-R+1;u<R;u++)
            if(CityFirstLayout.at(u,v,seed,city.faction).use()==CityFirstLayout.Use.HOME)
                beds.add(homeBed((city.x+u)*16,city.floor,(city.z+v)*16,CityFirstLayout.profile(city.faction)));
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
        if(near(structures.getLevelSeed(),chunk.getPos(),R+2)==null&&!reserved(structures.getLevelSeed(),chunk.getPos()))
            super.createStructures(regs,structures,manager,chunk,templates);
    }
    @Override public void buildSurface(WorldGenRegion region,StructureManager manager,RandomState rng,ChunkAccess chunk){
        var city=near(region.getSeed(),chunk.getPos(),R+5);
        // Natural noise fills bedrock/underground first; city pads intentionally trump surface ecology.
        super.buildSurface(region,manager,rng,chunk);
        if(city==null)return;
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
        Heightmap.primeHeightmaps(chunk,EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG,Heightmap.Types.OCEAN_FLOOR_WG));
    }
    @Override public void applyCarvers(WorldGenRegion region,long seed,RandomState rng,BiomeManager biomes,
            StructureManager structures,ChunkAccess chunk,GenerationStep.Carving step){
        if(!reserved(seed,chunk.getPos()))super.applyCarvers(region,seed,rng,biomes,structures,chunk,step);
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
        int x0=c.getPos().getMinBlockX(),z0=c.getPos().getMinBlockZ(),y=a.floor;
        var profile=CityFirstLayout.profile(a.faction);
        Block stone=stone(profile.palette());
        Block wood=switch(profile.palette()){case 1->Blocks.SPRUCE_PLANKS;case 2->Blocks.CHERRY_PLANKS;
            case 3->Blocks.DARK_OAK_PLANKS;case 4->Blocks.MANGROVE_PLANKS;default->Blocks.OAK_PLANKS;};
        var use=lot.use();
        boolean cross=u==0&&v==0;
        boolean edge=Math.abs(u)==R||Math.abs(v)==R;
        if(use==CityFirstLayout.Use.WALL||use==CityFirstLayout.Use.STREET&&edge){
            for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                boolean wall=(u==-R&&x<=2)||(u==R&&x>=13)||(v==-R&&z<=2)||(v==R&&z>=13);
                int lateral=Math.abs(u)==R?z:x;
                boolean opening=use==CityFirstLayout.Use.STREET&&lateral>=2&&lateral<=12;
                if(!wall)continue;
                int heart=Math.abs(u)==R&&Math.abs(v)==R?10:7;
                for(int h=1;h<=heart;h++)if(!opening||h>=6)
                    if(h<heart||((x+z)&2)==0)put(c,x0+x,y+h,z0+z,stone);
            }
        }
        if(use==CityFirstLayout.Use.STREET||use==CityFirstLayout.Use.SQUARE){
            for(int z=0;z<16;z++)for(int x=0;x<16;x++){
                boolean surface=cross||((u==0||Math.abs(u)==2&&!edge)&&x>=2&&x<=12)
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
        int lo=use==CityFirstLayout.Use.HOME?profile.homeInset():2,hi=15-lo;
        int h=use==CityFirstLayout.Use.HALL?7:use==CityFirstLayout.Use.MARKET?4:profile.minWall()+Math.floorMod(u*17+v*11+a.faction,profile.wallVariants());
        int dx=lot.faceX(),dz=lot.faceZ();
        for(int z=0;z<16;z++)for(int x=0;x<16;x++){
            boolean bx=x>=lo&&x<=hi&&z>=lo&&z<=hi;
            boolean hallway=dx<0&&x<=lo&&Math.abs(z-8)<=1||dx>0&&x>=hi&&Math.abs(z-8)<=1||
                dz<0&&z<=lo&&Math.abs(x-8)<=1||dz>0&&z>=hi&&Math.abs(x-8)<=1;
            if(hallway)put(c,x0+x,y,z0+z,stone);
            if(!bx)continue;
            put(c,x0+x,y,z0+z,wood);
            boolean wall=x==lo||x==hi||z==lo||z==hi;
            if(wall)for(int k=1;k<=h;k++){
                if(hallway&&use!=CityFirstLayout.Use.HOME&&k<=3)continue;
                if(hallway&&use==CityFirstLayout.Use.HOME&&(dx==0?x==8:z==8)&&k<=2)continue;
                boolean pane=k>=2&&k<=3&&((x+z)%4==0)&&x!=z&&x+z!=lo+hi;
                put(c,x0+x,y+k,z0+z,pane?Blocks.GLASS:k==1?stone:wood);
            }
            int pitch=Math.min(x-lo,hi-x)/profile.roofDivisor();
            for(int k=h+1;k<=h+1+pitch;k++)
                if(k==h+1+pitch||z==lo||z==hi)put(c,x0+x,y+k,z0+z,stone);
        }
        if(use==CityFirstLayout.Use.HOME){
            var facing=dx<0?Direction.WEST:dx>0?Direction.EAST:dz<0?Direction.NORTH:Direction.SOUTH;
            var door=switch(profile.palette()){case 1->Blocks.SPRUCE_DOOR;case 2->Blocks.CHERRY_DOOR;
                case 3->Blocks.DARK_OAK_DOOR;case 4->Blocks.MANGROVE_DOOR;default->Blocks.OAK_DOOR;};
            int doorX=dx<0?lo:dx>0?hi:8,doorZ=dz<0?lo:dz>0?hi:8;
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
    /** Mirrors WorldGenRegion's deferred block entity marker for newly generated protochunks. */
    private static void deferBlockEntity(ChunkAccess c,BlockPos p){
        var n=new CompoundTag();n.putString("id","DUMMY");
        n.putInt("x",p.getX());n.putInt("y",p.getY());n.putInt("z",p.getZ());c.setBlockEntityNbt(n);
    }

}
