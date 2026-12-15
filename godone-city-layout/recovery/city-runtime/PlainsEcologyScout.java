package dev.realwalkers.city;

import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Find the nearest actual-generating ordinary plains or sunflower plains, not snowy plains or river beds. */
final class PlainsEcologyScout {
    record Site(int x,int z,int maxY,int minDryY,int plains,int dry,int water,int samples,double distance) {}
    record Scan(int coarse,int candidates,List<Site> sites) {}
    private boolean considered;
    private ExecutorService worker;
    private CompletableFuture<Scan> running;
    private Path out;
    static void register(){
        var s=new PlainsEcologyScout();
        NeoForge.EVENT_BUS.addListener(s::tick);
        NeoForge.EVENT_BUS.addListener(s::stop);
    }
    private void tick(ServerTickEvent.Post e){
        var server=e.getServer();
        if(!CityStartupAdapter.isCanonicalWorld(server)||server.getTickCount()%20!=0)return;
        try{
            if(running!=null&&running.isDone()){
                var result=running.join();running=null;worker.shutdown();worker=null;
                CityStartupAdapter.publish(out,new Gson().toJson(Map.of("phase","NATIVE_NOISE_RECON_ONLY","purpose","FIRST_CITY_PLAINS",
                    "coarse",result.coarse(),"candidates",result.candidates(),"sites",result.sites())));
                LogUtils.getLogger().info("GODONE_FIRST_CITY_PLAINS_DONE coarse={} verified_noise_sites={} no_block_writes=true",result.coarse(),result.sites().size());
                return;
            }
            if(considered)return;
            String dir=System.getProperty("godone.city.capture.dir","");
            if(!dir.matches("/tmp/[A-Za-z0-9._-]+"))return;
            var base=Path.of(dir);
            var p=base.resolve("plains-scout.request");
            if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>100)return;
            considered=true;
            var f=Files.readString(p).strip().split("\\s+");
            final int x,z,radius;
            if(f.length==2&&"spawn".equals(f[0])){
                var spawn=server.overworld().getSharedSpawnPos();
                x=spawn.getX()>>4;z=spawn.getZ()>>4;radius=Integer.parseInt(f[1]);
            }else if(f.length==3){
                x=Integer.parseInt(f[0]);z=Integer.parseInt(f[1]);radius=Integer.parseInt(f[2]);
            }else return;
            if(radius<64||radius>384||Math.abs((long)x)>500_000||Math.abs((long)z)>500_000)return;
            out=base.resolve("trade-scout.json");if(Files.exists(out))return;
            final var level=server.overworld();
            if(!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator))return;
            worker=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"Godone-plains-scout");t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;});
            running=CompletableFuture.supplyAsync(()->scan(level,x,z,radius),worker);
            LogUtils.getLogger().info("GODONE_FIRST_CITY_PLAINS_START radius_chunks={}",radius);
        }catch(Exception ex){
            if(worker!=null){worker.shutdownNow();worker=null;}running=null;
            LogUtils.getLogger().warn("First city plains research stopped",ex);
        }
    }
    static Scan scan(ServerLevel level,int originX,int originZ,int radius){
        var source=level.getChunkSource();
        var sampler=source.randomState().sampler();
        var biomes=source.getGenerator().getBiomeSource();
        record Center(int x,int z,double dist) {}
        var possible=new ArrayList<Center>();
        int coarse=0;
        for(int x=-radius;x<=radius;x+=8)for(int z=-radius;z<=radius;z+=8){
            if(Thread.currentThread().isInterrupted())throw new CancellationException();
            double dist=Math.hypot(x,z);if(dist>radius)continue;
            int cx=originX+x,cz=originZ+z;coarse++;
            var h=biomes.getNoiseBiome(cx*4+2,17,cz*4+2,sampler);
            if(h.is(Biomes.PLAINS)||h.is(Biomes.SUNFLOWER_PLAINS))possible.add(new Center(cx,cz,dist));
        }
        possible.sort(Comparator.comparingDouble(Center::dist));
        var out=new ArrayList<Site>();
        var terrain=new HashMap<CityPlanner.Point,Optional<CityStartupAdapter.Terrain>>();
        int tested=0;
        for(var c:possible){
            if(tested++>=54||out.size()>=8)break;
            if(out.stream().anyMatch(p->Math.hypot(p.x()-c.x(),p.z()-c.z())<22))continue;
            int dry=0,plains=0,wet=0,top=Integer.MIN_VALUE,bottom=Integer.MAX_VALUE;
            for(int x=-12;x<=12;x+=4)for(int z=-12;z<=12;z+=4){
                if(Thread.currentThread().isInterrupted())throw new CancellationException();
                var p=new CityPlanner.Point(c.x()+x,c.z()+z);
                var t=terrain.computeIfAbsent(p,k->Optional.ofNullable(estimate(level,k.x(),k.z()))).orElse(null);
                if(t==null)continue;
                if(t.water()){wet++;continue;}
                var h=biomes.getNoiseBiome(p.x()*4+2,t.y()>>2,p.z()*4+2,sampler);
                if(h.is(Biomes.PLAINS)||h.is(Biomes.SUNFLOWER_PLAINS))plains++;
                dry++;top=Math.max(top,t.y());bottom=Math.min(bottom,t.y());
            }
            if(dry>=35&&plains>=29&&top-bottom<=22)
                out.add(new Site(c.x(),c.z(),top,bottom,plains,dry,wet,49,c.dist()*16));
        }
        out.sort(Comparator.<Site>comparingInt(p->-(p.plains()*3-(p.maxY()-p.minDryY())+Math.min(6,p.water())*2))
            .thenComparingDouble(Site::distance));
        return new Scan(coarse,possible.size(),out);
    }
    /** Native current generator profile, including ReTerraForged's own noise settings. */
    static CityStartupAdapter.Terrain estimate(ServerLevel level,int cx,int cz){
        var source=level.getChunkSource();
        if(!(source.getGenerator() instanceof NoiseBasedChunkGenerator g)
            || !net.minecraft.world.level.Level.OVERWORLD.equals(level.dimension()))return null;
        int x=cx*16+8,z=cz*16+8;
        var state=source.randomState();
        var col=g.getBaseColumn(x,z,level,state);
        for(int y=level.getMaxBuildHeight()-1;y>=level.getMinBuildHeight();y--){
            var b=col.getBlock(y);
            if(b.isAir())continue;
            var fluid=b.getFluidState();
            if(!fluid.isEmpty()&&!fluid.is(net.minecraft.tags.FluidTags.WATER))return null;
            boolean forest=g.getBiomeSource().getNoiseBiome(x>>2,y>>2,z>>2,state.sampler()).is(net.minecraft.tags.BiomeTags.IS_FOREST);
            boolean water=fluid.is(net.minecraft.tags.FluidTags.WATER)||b.is(net.minecraft.world.level.block.Blocks.ICE)
                ||b.is(net.minecraft.world.level.block.Blocks.PACKED_ICE);
            return new CityStartupAdapter.Terrain(cx,cz,y,water,forest,true);
        }
        return null;
    }
    private void stop(ServerStoppingEvent e){
        if(running!=null){running.cancel(true);running=null;}
        if(worker!=null){worker.shutdownNow();worker=null;}considered=false;
    }
}
