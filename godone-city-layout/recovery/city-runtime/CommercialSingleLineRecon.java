package dev.realwalkers.city;

import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Samples one supplied city-gate alignment. Never requests chunks or places any blocks. */
final class CommercialSingleLineRecon {
    private record Point(int x,int z) {}
    private final AtomicBoolean stopping=new AtomicBoolean();
    private ExecutorService worker;
    private CompletableFuture<String> pending;
    private boolean started;
    private MinecraftServer owner;
    private Path output;
    static void register() {
        var task=new CommercialSingleLineRecon();
        NeoForge.EVENT_BUS.addListener(task::tick);
        NeoForge.EVENT_BUS.addListener(task::stop);
    }
    private void stop(ServerStoppingEvent event) {
        if(owner!=null&&event.getServer()!=owner)return;
        stopping.set(true);
        if(pending!=null)pending.cancel(true);
        if(worker!=null)worker.shutdownNow();
        pending=null;worker=null;started=false;owner=null;
    }
    private void tick(ServerTickEvent.Post event) {
        var server=event.getServer();
        if(!CityStartupAdapter.isCanonicalWorld(server)||server.getTickCount()%20!=0||server.getPlayerCount()!=1)return;
        if(pending!=null) {
            if(owner!=server||!pending.isDone())return;
            try {
                var rows=pending.join();CityStartupAdapter.publish(output,rows);
                LogUtils.getLogger().info("GODONE_SINGLE_LINE_RECON_SAVED read_only=true");
            } catch(Exception ex) {LogUtils.getLogger().warn("Godone single line reconnaissance did not finish",ex);}
            finally {pending=null;worker.shutdown();worker=null;}
            return;
        }
        if(started)return;
        String dir=System.getProperty("godone.city.capture.dir","");
        if(!dir.matches("/tmp/[A-Za-z0-9._-]+"))return;
        Path request=Path.of(dir,"single-line-recon.request");
        output=Path.of(dir,"single-line-native.tsv");
        if(!Files.isRegularFile(request,LinkOption.NOFOLLOW_LINKS)||Files.exists(output))return;
        started=true;owner=server;stopping.set(false);
        try {
            var level=server.overworld();
            if(Files.size(request)>40_000||!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator))return;
            var lines=Files.readAllLines(request);
            if(lines.size()<3||lines.size()>801||Long.parseLong(lines.getFirst())!=level.getSeed())return;
            var points=new ArrayList<Point>();
            for(String line:lines.subList(1,lines.size())){
                String[] fields=line.trim().split("\\s+");
                if(fields.length!=2)throw new IllegalArgumentException("invalid route point");
                int x=Integer.parseInt(fields[0]),z=Integer.parseInt(fields[1]);
                if(Math.abs((long)x)>28_000_000||Math.abs((long)z)>28_000_000)throw new IllegalArgumentException("outside survey bounds");
                if(!points.isEmpty()&&Math.hypot((double)x-points.getLast().x(),(double)z-points.getLast().z())>32)
                    throw new IllegalArgumentException("route has a jump");
                points.add(new Point(x,z));
            }
            var random=level.getChunkSource().randomState();
            worker=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"Godone single-line native survey");t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;});
            pending=CompletableFuture.supplyAsync(()->{
                var out=new StringBuilder("x\tz\ty\tkind\tsource\n");
                for(var p:points){
                    if(stopping.get()||Thread.currentThread().isInterrupted())throw new CancellationException();
                    var column=generator.getBaseColumn(p.x(),p.z(),level,random);
                    int y=level.getMaxBuildHeight()-1;String kind="UNKNOWN";
                    for(;y>=level.getMinBuildHeight();y--){
                        var state=column.getBlock(y);
                        if(state.isAir())continue;
                        var f=state.getFluidState();
                        kind=f.isEmpty()?"LAND":f.is(FluidTags.WATER)?"WATER":f.is(FluidTags.LAVA)?"LAVA":"OTHER_FLUID";
                        break;
                    }
                    out.append(p.x()).append('\t').append(p.z()).append('\t').append(y).append('\t')
                        .append(kind).append("\tNATIVE_NOISE_ESTIMATE\n");
                }
                return out.toString();
            },worker);
            LogUtils.getLogger().info("GODONE_SINGLE_LINE_RECON_START points={} read_only=true",points.size());
        } catch(Exception ex) {LogUtils.getLogger().warn("Godone single-line reconnaissance request rejected",ex);}
    }
}
