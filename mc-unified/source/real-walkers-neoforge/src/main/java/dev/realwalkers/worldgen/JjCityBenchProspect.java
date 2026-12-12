package dev.realwalkers.worldgen;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.QuartPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** A bounded, noise-only shortlist, not permission to generate a city or a loaded-chunk survey. */
@EventBusSubscriber(modid="realwalkers")
public final class JjCityBenchProspect {
    private static final int STRIDE=192, MAX_CANDIDATES=128;
    private static final int[] OFFSETS={-64,-32,0,32,64};
    private static Job job;
    private record Point(int x,int z,String biome,long distance) {}
    private record Bench(Point point,int low,int high,int dry) {}
    private static final class Job {
        final CommandSourceStack source;
        final ServerLevel level;
        final JjNoiseSurface query;
        final int x,z,side;
        final ArrayList<Point> points=new ArrayList<>();
        final ArrayList<Bench> dry=new ArrayList<>();
        int grid,col,probe,low=9999,high=-9999,count;
        Job(CommandSourceStack source,int radius) {
            this.source=source;
            level=source.getLevel();
            query=JjNoiseSurface.from(level);
            x=(int)Math.floor(source.getPosition().x);
            z=(int)Math.floor(source.getPosition().z);
            side=2*(radius/STRIDE)+1;
        }
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        if (!NationSurvey.ENABLED) return;
        event.getDispatcher().register(Commands.literal("jjcitybench")
            .requires(s->s.hasPermission(2)&&!s.getServer().isDedicatedServer()
                &&s.getLevel().dimension().equals(Level.OVERWORLD)
                &&"JJ Nations QA".equals(s.getServer().getWorldData().getLevelName()))
            .then(Commands.argument("radius",IntegerArgumentType.integer(768,16384))
                .executes(c->start(c.getSource(),IntegerArgumentType.getInteger(c,"radius"))))
            .then(Commands.literal("stop").executes(c->{Job old=job;job=null;return old==null?0:1;})));
    }

    private static int start(CommandSourceStack s,int radius) {
        if (job!=null) return 0;
        job=new Job(s,radius);
        s.sendSuccess(()->Component.literal("City bench prospect started; terrain is not loaded or modified."),false);
        return 1;
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent event) { job=null; }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        var j=job;
        if (j==null||event.getServer()!=j.level.getServer()
                ||event.getServer().getCurrentSmoothedTickTime()>45||NationSurvey.collectorBusy(event.getServer())) return;
        if (j.grid<j.side*j.side) {
            var source=j.level.getChunkSource();
            var biomeSource=source.getGenerator().getBiomeSource();
            var sampler=source.randomState().sampler();
            int end=Math.min(j.side*j.side,j.grid+160), half=j.side/2;
            for (;j.grid<end;j.grid++) {
                int dx=(j.grid%j.side-half)*STRIDE,dz=(j.grid/j.side-half)*STRIDE;
                int x=j.x+dx,z=j.z+dz;
                var key=biomeSource.getNoiseBiome(QuartPos.fromBlock(x),QuartPos.fromBlock(104),
                    QuartPos.fromBlock(z),sampler).unwrapKey().orElse(null);
                if (key==null) continue;
                String name=key.location().getPath();
                if (List.of("plains","sunflower_plains","snowy_plains","meadow","savanna","forest","birch_forest").contains(name))
                    j.points.add(new Point(x,z,name,(long)dx*dx+(long)dz*dz));
            }
            if (j.grid==j.side*j.side) {
                j.points.sort(Comparator.comparingLong(Point::distance));
                if (j.points.size()>MAX_CANDIDATES) j.points.subList(MAX_CANDIDATES,j.points.size()).clear();
            }
            return;
        }
        long stop=System.nanoTime()+8_000_000;
        int work=0;
        while (j.col<j.points.size()&&work<24&&System.nanoTime()<stop) {
            var p=j.points.get(j.col);
            int i=j.probe++;
            int x=p.x+OFFSETS[i%5],z=p.z+OFFSETS[i/5];
            var h=j.query.at(x,z);
            work++;
            // Height estimates alone cannot verify trees, caves, or dry feet.
            // Keep a six-block margin above sea level and reject if the terrain is submerged.
            if (h.floor()>=j.query.generator().getSeaLevel()+6&&h.surface()==h.floor()) {
                j.low=Math.min(j.low,(int)h.floor());j.high=Math.max(j.high,(int)h.floor());j.count++;
            }
            if (j.probe==1&&j.count==0) { // early sample excludes sea-edge patches
                j.col++;j.low=9999;j.high=-9999;j.count=0;j.probe=0;
            } else if (j.probe==25) {
                if (j.count==25) j.dry.add(new Bench(p,j.low,j.high,j.count));
                j.col++;j.low=9999;j.high=-9999;j.count=0;j.probe=0;
            }
        }
        if (j.col==j.points.size()) {
            job=null;
            j.dry.sort(Comparator.comparingInt(b->b.high-b.low));
            LogUtils.getLogger().info("JJ_CITY_BENCH done grid={} inspected={} allDry={}",j.grid,j.col,j.dry.size());
            for (Bench b:j.dry.stream().limit(12).toList()) {
                String m="JJ_CITY_BENCH candidate "+b.point.x+" "+b.point.z+" "+b.point.biome+
                    " band="+b.low+".."+b.high+" relief="+(b.high-b.low)+" dry="+b.dry+"/25";
                LogUtils.getLogger().info(m);
                j.source.sendSuccess(()->Component.literal(m),false);
            }
        }
    }
}
