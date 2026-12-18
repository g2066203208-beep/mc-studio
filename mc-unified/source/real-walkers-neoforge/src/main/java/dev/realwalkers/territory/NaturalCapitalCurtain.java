package dev.realwalkers.territory;

import com.mojang.logging.LogUtils;
import dev.realwalkers.GodoneNaturalRealms;
import dev.realwalkers.SettlementMap;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Physical village masonry, independently of administrative borders and ward rendering. */
@EventBusSubscriber(modid="realwalkers")
public final class NaturalCapitalCurtain {
    private static final String CAPITAL="realm_001";
    private static final TicketType<Long> TICKET=TicketType.create("godone_natural_capital_wall",Long::compareTo);
    private static final Map<MinecraftServer,Job> RUNS=new WeakHashMap<>();
    private static final org.slf4j.Logger LOG=LogUtils.getLogger();
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private record C(int x,int z){C move(int dx,int dz){return new C(x+dx,z+dz);}}
    private record Edit(BlockPos at,BlockState old,BlockState next){}
    private static final int[][] CARD={{-1,0},{1,0},{0,-1},{0,1}};
    private static final class Progress extends SavedData{
        static final Factory<Progress> FACTORY=new Factory<>(Progress::new,Progress::load,null);
        final Set<Long> checked=new HashSet<>();int signature,columns,blocked;
        static Progress load(CompoundTag t,HolderLookup.Provider p){
            var v=new Progress();v.signature=t.getInt("Signature");v.columns=t.getInt("Columns");v.blocked=t.getInt("Blocked");
            for(long id:t.getLongArray("Checked"))v.checked.add(id);return v;
        }
        @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider p){
            t.putInt("Signature",signature);t.putInt("Columns",columns);t.putInt("Blocked",blocked);
            t.putLongArray("Checked",checked.stream().mapToLong(Long::longValue).toArray());return t;
        }
    }
    private static Set<C> core(TerritoryHundredPlan.Claim c){
        var inset=new HashSet<C>();
        for(int x=c.minX();x<=c.maxX();x++)for(int z=c.minZ();z<=c.maxZ();z++){
            boolean thick=true;
            for(int a=-1;a<=1;a++)for(int b=-1;b<=1;b++)thick&=c.owns(x+a,z+b);
            if(thick)inset.add(new C(x,z));
        }
        var kept=Set.<C>of();
        while(!inset.isEmpty()){
            var todo=new ArrayDeque<C>();var component=new HashSet<C>();
            var first=inset.iterator().next();todo.add(first);inset.remove(first);
            while(!todo.isEmpty()){var p=todo.remove();component.add(p);
                for(var dir:CARD){var n=p.move(dir[0],dir[1]);if(inset.remove(n))todo.add(n);}}
            if(component.size()>kept.size())kept=component;
        }
        return Set.copyOf(kept);
    }
    private static TerritoryMapGeometry geometry(Set<C> core){
        var edges=new ArrayList<String>();
        for(var p:core){
            int x=p.x*16,z=p.z*16;
            if(!core.contains(p.move(-1,0)))edges.add(x+" "+z+" "+x+" "+(z+16));
            if(!core.contains(p.move(1,0)))edges.add((x+16)+" "+z+" "+(x+16)+" "+(z+16));
            if(!core.contains(p.move(0,-1)))edges.add(x+" "+z+" "+(x+16)+" "+z);
            if(!core.contains(p.move(0,1)))edges.add(x+" "+(z+16)+" "+(x+16)+" "+(z+16));
        }
        return TerritoryMapGeometry.fromOutlines(Map.of(CAPITAL,edges));
    }
    private static List<TownWallFootprint.Gate> gates(ServerLevel l,TerritoryMapGeometry g,List<TerritoryHundredPlan.Claim> claims){
        var marks=new ArrayList<FactionRoadAlignment.Mark>();
        TerritoryHundredRuntime.roadNetwork(l.getServer()).ifPresent(graph->{
            for(var link:graph.links())if(link.from().equals(CAPITAL)||link.to().equals(CAPITAL))marks.addAll(FactionRoadAlignment.sample(link,claims));
        });
        var results=new ArrayList<TownWallFootprint.Gate>();
        for(var side:g.borders()){
            boolean vertical=side.x1()==side.x2();
            for(var m:marks){
                if(results.size()>=32)return List.copyOf(results);
                double cross=vertical?m.x():m.z(), axis=vertical?m.z():m.x();
                int fixed=vertical?side.x1():side.z1(), lo=vertical?side.z1():side.x1();
                if(Math.abs(cross-fixed)>.6||axis<lo||axis>=lo+16)continue;
                int x=vertical?fixed:(int)Math.round(axis),z=vertical?(int)Math.round(axis):fixed;
                if(results.stream().noneMatch(q->Math.abs(q.x()-x)+Math.abs(q.z()-z)<24))
                    results.add(new TownWallFootprint.Gate(x,z,11,vertical));
            }
        }
        // Natural land can have no registered trade alignment yet. Leave entrances
        // on all four approaches before placing a single solid curtain column.
        var edges=g.borders();
        int minX=edges.stream().mapToInt(TerritoryMapGeometry.Border::x1).min().orElseThrow();
        int maxX=edges.stream().mapToInt(TerritoryMapGeometry.Border::x2).max().orElseThrow();
        int minZ=edges.stream().mapToInt(TerritoryMapGeometry.Border::z1).min().orElseThrow();
        int maxZ=edges.stream().mapToInt(TerritoryMapGeometry.Border::z2).max().orElseThrow();
        int midX=(minX+maxX)/2,midZ=(minZ+maxZ)/2;
        var generator=l.getChunkSource().getGenerator();var random=l.getChunkSource().randomState();
        for(int k=0;k<4;k++){
            final int side=k;
            int best=Integer.MAX_VALUE;TownWallFootprint.Gate candidate=null;
            for(var b:edges){
                boolean vertical=b.x1()==b.x2();
                if(side<2?!vertical:vertical)continue;
                int x=(b.x1()+b.x2())/2,z=(b.z1()+b.z2())/2;
                int depth=switch(side){case 0->x-minX;case 1->maxX-x;case 2->z-minZ;default->maxZ-z;};
                if(depth>48||results.stream().anyMatch(q->Math.abs(q.x()-x)+Math.abs(q.z()-z)<32))continue;
                boolean water=false;int low=999,high=-999;
                for(int d=-5;d<=5;d+=5)for(int along=-8;along<=8;along+=8){
                    int bx=x+(vertical?d:along),bz=z+(vertical?along:d);
                    int floor=generator.getBaseHeight(bx,bz,Heightmap.Types.OCEAN_FLOOR_WG,l,random);
                    int surface=generator.getBaseHeight(bx,bz,Heightmap.Types.WORLD_SURFACE_WG,l,random);
                    water|=surface-floor>1||floor<l.getSeaLevel()-1;
                    low=Math.min(low,floor);high=Math.max(high,floor);
                }
                int cost=(water?10000:0)+(high-low)*25+depth*3+(vertical?Math.abs(z-midZ):Math.abs(x-midX));
                if(cost<best){best=cost;candidate=new TownWallFootprint.Gate(x,z,11,vertical);}
            }
            if(candidate!=null)results.add(candidate);
        }
        return List.copyOf(results);
    }
    private static final class Job{
        final List<Map.Entry<ChunkPos,List<TownWallFootprint.Column>>> parcels;final Progress p;
        ChunkPos held;int i,j,waiting,written,blocked;
        Job(ServerLevel l,TerritoryHundredPlan.Claim claim,List<TerritoryHundredPlan.Claim> claims,BlockPos focus){
            p=l.getDataStorage().computeIfAbsent(Progress.FACTORY,"godone_natural_capital_curtain");
            var mask=core(claim);if(mask.size()<16){parcels=List.of();return;}
            var shape=geometry(mask);var portals=gates(l,shape,claims);
            if(portals.isEmpty()){LOG.warn("GODONE_CURTAIN deferred: no reserved access");parcels=List.of();return;}
            int signature=Objects.hash(mask,portals);
            // Never lay a second perimeter over a pre-existing one as geometry changes.
            if(p.signature!=0&&p.signature!=signature){LOG.warn("GODONE_CURTAIN outline changed; retained existing masonry");parcels=List.of();return;}
            p.signature=signature;p.setDirty();
            var grouped=new HashMap<ChunkPos,List<TownWallFootprint.Column>>();
            for(var c:TownWallFootprint.plan(shape,CAPITAL,TownWallFootprint.Profile.STARTER_WOOD_STONE,portals))
                grouped.computeIfAbsent(new ChunkPos(c.x()>>4,c.z()>>4),k->new ArrayList<>()).add(c);
            parcels=grouped.entrySet().stream().filter(e->!p.checked.contains(e.getKey().toLong()))
                .sorted(Comparator.<Map.Entry<ChunkPos,List<TownWallFootprint.Column>>>comparingInt(e->
                    Math.abs(e.getKey().x-(focus.getX()>>4))+Math.abs(e.getKey().z-(focus.getZ()>>4)))
                    .thenComparingLong(e->e.getKey().toLong())).toList();
            LOG.info("GODONE_CURTAIN_PLAN coreChunks={} wallChunks={} plannedGateOpenings={}",mask.size(),grouped.size(),portals.size());
        }
        boolean step(ServerLevel l){
            if(i>=parcels.size())return true;
            var group=parcels.get(i);var c=group.getKey();
            if(held==null){held=c;l.getChunkSource().addRegionTicket(TICKET,c,0,c.toLong());}
            if(l.getChunkSource().getChunkNow(c.x,c.z)==null){if(++waiting>180){release(l);waiting=0;i++;}return false;}
            var cols=group.getValue();
            for(int end=Math.min(cols.size(),j+12);j<end;j++){
                if(place(l,cols.get(j)))written++;else blocked++;
            }
            if(j==cols.size()){
                p.checked.add(c.toLong());p.columns+=written;p.blocked+=blocked;p.setDirty();
                LOG.info("GODONE_CURTAIN_MASONRY chunk={} columns={} blocked={} total={}",c,written,blocked,p.columns);
                release(l);i++;j=waiting=written=blocked=0;
            }
            return false;
        }
        void release(ServerLevel l){if(held!=null){l.getChunkSource().removeRegionTicket(TICKET,held,0,held.toLong());held=null;}}
    }
    private static boolean place(ServerLevel l,TownWallFootprint.Column c){
        int x=c.x(),z=c.z();
        if(!SettlementMap.get(l).settlementAt(new ChunkPos(x>>4,z>>4)).filter(CAPITAL::equals).isPresent())return false;
        int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
        var at=new BlockPos(x,y,z);var old=l.getBlockState(at);
        if(old.is(Blocks.SNOW)){at=at.below();old=l.getBlockState(at);}
        if(!old.getFluidState().isEmpty()||old.is(BlockTags.ICE)||l.getBlockEntity(at)!=null||
            !(old.is(BlockTags.DIRT)||old.is(Blocks.STONE)||old.is(Blocks.ANDESITE)||old.is(Blocks.SNOW_BLOCK)||old.is(Blocks.GRAVEL))
            ||!old.isFaceSturdy(l,at,Direction.UP))return false;
        var plan=new ArrayList<Edit>();
        for(int h=1;h<=c.height()+7;h++){
            var b=at.above(h);var prev=l.getBlockState(b);
            if(l.getBlockEntity(b)!=null||!prev.getFluidState().isEmpty()||
                !(prev.isAir()||prev.is(Blocks.SNOW)||prev.is(Blocks.SHORT_GRASS)||prev.is(Blocks.TALL_GRASS)||
                  prev.is(Blocks.FERN)||prev.is(Blocks.LARGE_FERN)||prev.is(BlockTags.LEAVES)||prev.is(BlockTags.FLOWERS)))return false;
            int grain=Math.floorMod(x*73^z*131^h*59,31);
            var next=h<=2||h==11?Blocks.POLISHED_ANDESITE:h<5&&grain<3?Blocks.MOSSY_STONE_BRICKS:
                grain==0?Blocks.CRACKED_STONE_BRICKS:Blocks.STONE_BRICKS;
            plan.add(new Edit(b,prev,next.defaultBlockState()));
        }
        var done=new ArrayList<Edit>();
        for(var e:plan){
            if(!l.getBlockState(e.at).equals(e.old)||!l.setBlock(e.at,e.next,FLAGS)){
                for(var d:done.reversed())l.setBlock(d.at,d.old,FLAGS);return false;
            }
            done.add(e);
        }
        return !done.isEmpty();
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var s=e.getServer();if(s.getTickCount()%5!=0)return;
        var l=s.overworld();if(!GodoneNaturalRealms.enabled(l)||s.getPlayerList().getPlayers().isEmpty())return;
        if(l.getChunkSource().getGenerator() instanceof dev.realwalkers.worldgen.CityFirstGenerator)return;
        var j=RUNS.get(s);
        if(j==null){
            if(s.getTickCount()%100!=0)return;
            var p=s.getPlayerList().getPlayers().getFirst();
            if(p.level()!=l||!p.isAlive()||!SettlementMap.get(l).settlementAt(p.chunkPosition()).filter(CAPITAL::equals).isPresent())return;
            var claims=TerritoryHundredRuntime.claims(s);
            var c=claims.stream().filter(q->q.id().equals(CAPITAL)).findFirst().orElse(null);
            if(c==null)return;j=new Job(l,c,claims,p.blockPosition());RUNS.put(s,j);
        }
        if(j.step(l)){j.release(l);}
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){
        var j=RUNS.remove(e.getServer());if(j!=null)j.release(e.getServer().overworld());
    }
}
