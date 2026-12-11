package dev.realwalkers.worldgen;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.realwalkers.SettlementMap;
import net.minecraft.world.level.ChunkPos;
import com.mojang.logging.LogUtils;
import dev.realwalkers.worldgen.NationLayoutPlanner.*;
import dev.realwalkers.NationWalkerProbe;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Opt-in survey. Only the explicit register command writes a named route to settlement data. */
@EventBusSubscriber(modid="realwalkers")
public final class NationSurvey {
    public static final boolean ENABLED = Boolean.getBoolean("realwalkers.nationSurveyQa");
    private static final int SAMPLES_PER_TICK = 8;
    private static final Map<MinecraftServer, Survey> ACTIVE = new WeakHashMap<>();

    private record Survey(CommandSourceStack source, ServerLevel level, Cell center, int radius,
                          Map<Cell, Ground> survey, int cursor, int coverageCount, CompletableFuture<SurveyResult> result) {}
    private record SurveyResult(Plan plan, Map.Entry<Cell,Ground> lowestFooting) {}
    private static final Map<ServerLevel, Plan> LATEST = new WeakHashMap<>();
    private static final Map<MinecraftServer, RoadCheck> CHECKS = new WeakHashMap<>();
    private record Probe(ServerLevel level, NationWalkerProbe runner) {}
    private static final Map<MinecraftServer, Probe> PROBES = new WeakHashMap<>();
    private record Registration(String name,String from,String to) {}
    private record RoadCheck(CommandSourceStack source, List<Cell> cells, LoadedRoadSurface collector,
                             int x1, int z1, int x2, int z2, boolean walker, Registration registration,
                             CompletableFuture<Optional<List<RoadFootpath.Point>>> result) {}

    private NationSurvey() {}

    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        if (!ENABLED) return;
        event.getDispatcher().register(Commands.literal("nationplan")
            .requires(s -> s.hasPermission(2))
            .then(Commands.literal("archive").executes(c->replayArchive(c.getSource())))
            .then(Commands.argument("radius_chunks", IntegerArgumentType.integer(24, 64))
                .executes(c -> start(c.getSource(), IntegerArgumentType.getInteger(c,"radius_chunks")))));
        var distance=Commands.argument("east_blocks",IntegerArgumentType.integer(4,48))
            .executes(c->localRoad(c.getSource(),IntegerArgumentType.getInteger(c,"east_blocks"),false,null))
            .then(Commands.literal("walker")
                .executes(c->localRoad(c.getSource(),IntegerArgumentType.getInteger(c,"east_blocks"),true,null)))
            .then(Commands.literal("register")
                .requires(c->!c.getServer().isDedicatedServer())
                .then(Commands.argument("road",StringArgumentType.word())
                    .then(Commands.argument("from",StringArgumentType.word())
                        .then(Commands.argument("to",StringArgumentType.word())
                            .executes(c->localRoad(c.getSource(),IntegerArgumentType.getInteger(c,"east_blocks"),false,
                                new Registration(StringArgumentType.getString(c,"road"),
                                    StringArgumentType.getString(c,"from"),StringArgumentType.getString(c,"to"))))))));
        event.getDispatcher().register(Commands.literal("nationroadcheck")
            .requires(s -> s.hasPermission(2))
            .then(Commands.literal("regional").then(Commands.argument("index", IntegerArgumentType.integer(1))
                .executes(c -> regionalRoad(c.getSource(), IntegerArgumentType.getInteger(c, "index")))))
            .then(Commands.literal("local").then(distance)));
    }

    static List<Cell> regionalCells(ServerLevel level,int index) {
        Plan plan=LATEST.get(level);
        return plan!=null&&index>=1&&index<=plan.roads().size()
            ? List.copyOf(plan.roads().get(index-1).waypoints()) : List.of();
    }

    static boolean collectorBusy(MinecraftServer server) {
        return ACTIVE.containsKey(server)||CHECKS.containsKey(server)||PROBES.containsKey(server);
    }

    private static int regionalRoad(CommandSourceStack source, int index) {
        Plan plan = LATEST.get(source.getLevel());
        if (plan == null || index > plan.roads().size()) {
            source.sendFailure(Component.literal("No such regional corridor. Run /nationplan first."));
            return 0;
        }
        List<Cell> cells = plan.roads().get(index - 1).waypoints();
        if (cells.isEmpty()) return 0;
        Cell a = cells.getFirst(), b = cells.getLast();
        return startRoad(source, cells, a.x()*16+8, a.z()*16+8, b.x()*16+8, b.z()*16+8,false,null);
    }

    private static int localRoad(CommandSourceStack source, int east, boolean walker, Registration registration) {
        BlockPos start = BlockPos.containing(source.getPosition());
        int x = start.getX(), z = start.getZ();
        List<Cell> cells = new ArrayList<>();
        for (int cx = x >> 4; cx <= (x + east) >> 4; cx++) cells.add(new Cell(cx, z >> 4));
        return startRoad(source, List.copyOf(cells), x, z, x + east, z,walker,registration);
    }

    private static int startRoad(CommandSourceStack source, List<Cell> cells, int x1, int z1, int x2, int z2, boolean walker, Registration registration) {
        ServerLevel level = source.getLevel();
        if (!level.dimension().equals(Level.OVERWORLD) || CHECKS.containsKey(level.getServer()) ||
                ACTIVE.containsKey(level.getServer()) || PROBES.containsKey(level.getServer()) || NationRoadStage.busy(level.getServer()) || cells.size() > RoadFootpath.MAX_CORRIDOR_CHUNKS) {
            source.sendFailure(Component.literal("Road check requires Overworld, no active survey, and at most 96 chunks."));
            return 0;
        }
        CHECKS.put(level.getServer(), new RoadCheck(source, cells, new LoadedRoadSurface(cells), x1,z1,x2,z2,walker,registration,null));
        source.sendSuccess(() -> Component.literal("Checking a walking route in " + cells.size() +
            " already-loaded chunks. "+(walker?"One QA Walker will attempt the route.":"No blocks or entities will be placed.")), false);
        return 1;
    }

    private static void tickRoad(MinecraftServer server) {
        RoadCheck check = CHECKS.get(server);
        if (check == null) return;
        try {
            if (check.result != null) {
                if (!check.result.isDone()) return;
                CHECKS.remove(server);
                var result = check.result.join();
                if (result.isEmpty()) {
                    roadFailure(check, "no continuous dry walkable path in surveyed corridor");
                } else {
                    var points = result.get();
                    check.source.sendSuccess(() -> Component.literal("Verified " + (points.size()-1) +
                        " walking steps, no blocks placed. " + points.getFirst() + " to " + points.getLast()), false);
                    LogUtils.getLogger().info("[Nation Road Check] walking_steps={}, path={}", points.size()-1, points);
                    if(check.registration!=null) {
                        var request=check.registration;
                        var level=check.source.getLevel();
                        var corridor=check.cells.stream().map(c->new ChunkPos(c.x(),c.z())).toList();
                        var nodes=points.stream().map(p->new BlockPos(p.x(),p.y(),p.z())).toList();
                        if(nodes.stream().anyMatch(p->level.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4)==null || !safe(level,p))
                            || !SettlementMap.get(level).installVerifiedRoad(request.name,request.from,request.to,corridor,nodes)) {
                            roadFailure(check,"road name, settlement endpoints, or current terrain failed validation");
                        } else {
                            check.source.sendSuccess(()->Component.literal("Saved trail "+request.name+" ("+nodes.size()+" waypoints) to settlement data."),false);
                            LogUtils.getLogger().info("[Nation Road Check] registered name={} nodes={}",request.name,nodes.size());
                        }
                    }
                    if(check.walker) {
                        var probe=NationWalkerProbe.start(check.source,points);
                        if(probe==null)roadFailure(check,"QA Walker could not start safely");
                        else PROBES.put(server,new Probe(check.source.getLevel(),probe));
                    }
                }
                return;
            }
            if (!check.collector.step(check.source.getLevel())) return;
            int missing = check.collector.missingChunks();
            if (missing != 0) {
                CHECKS.remove(server);
                roadFailure(check, missing + " chunks unavailable during sampling");
                return;
            }
            var terrain = check.collector.snapshot();
            var a = terrain.at(check.x1,check.z1);
            var b = terrain.at(check.x2,check.z2);
            if (a.isEmpty() || b.isEmpty()) {
                CHECKS.remove(server);
                roadFailure(check, "an endpoint lacks dry footing or headroom");
                return;
            }
            var start = new RoadFootpath.Point(check.x1,a.get().feetY(),check.z1);
            var end = new RoadFootpath.Point(check.x2,b.get().feetY(),check.z2);
            var future = CompletableFuture.supplyAsync(() -> RoadFootpath.refine(check.cells,start,end,terrain));
            CHECKS.put(server,new RoadCheck(check.source,check.cells,check.collector,check.x1,check.z1,check.x2,check.z2,check.walker,check.registration,future));
        } catch (RuntimeException error) {
            CHECKS.remove(server);
            LogUtils.getLogger().warn("Nation road solver failed", error);
            roadFailure(check,"solver error");
        }
    }

    private static void roadFailure(RoadCheck check, String reason) {
        check.source.sendFailure(Component.literal("Nation road check: " + reason + "; no blocks placed."));
        LogUtils.getLogger().info("[Nation Road Check] rejected={}, endpoints={},{} to {},{}",reason,
            check.x1,check.z1,check.x2,check.z2);
    }

    private static int replayArchive(CommandSourceStack source) {
        ServerLevel level=source.getLevel();
        if(!level.dimension().equals(Level.OVERWORLD) || ACTIVE.containsKey(level.getServer()) || CHECKS.containsKey(level.getServer()) || NationRoadStage.busy(level.getServer())){
            source.sendFailure(Component.literal("Archive replay needs the Overworld and no survey in progress."));
            return 0;
        }
        var coverage=NationSurveyCoverage.get(level).snapshot();
        if(coverage.isEmpty()){
            source.sendFailure(Component.literal("Nothing recorded yet. Use /nationplan 24 first."));
            return 0;
        }
        BlockPos origin=BlockPos.containing(source.getPosition());
        var center=new Cell(origin.getX()>>4,origin.getZ()>>4);
        long seed=level.getSeed();
        var future=CompletableFuture.supplyAsync(()->solve(coverage,center,seed));
        ACTIVE.put(level.getServer(),new Survey(source,level,center,0,Map.of(),0,coverage.size(),future));
        source.sendSuccess(()->Component.literal("Replaying "+coverage.size()+
            " archived terrain observations. No chunk loading, block placement or population changes."),false);
        return 1;
    }

    private static SurveyResult solve(Map<Cell,Ground> snapshot, Cell center, long seed){
        var plan=NationLayoutPlanner.plan(snapshot,center,Rules.firstRegion(),seed);
        var low=snapshot.entrySet().stream()
            .filter(e->e.getValue().dry()&&e.getValue().clear()&&e.getValue().buildableFraction()>=.68)
            .min(Comparator.<Map.Entry<Cell,Ground>>comparingInt(e->e.getValue().elevation())
                .thenComparingDouble(e->e.getKey().distance(center))
                .thenComparingInt(e->e.getKey().x()).thenComparingInt(e->e.getKey().z())).orElse(null);
        return new SurveyResult(plan,low);
    }

    private static int start(CommandSourceStack source, int radius) {
        ServerLevel level = source.getLevel();
        if (!level.dimension().equals(Level.OVERWORLD) || ACTIVE.containsKey(level.getServer()) || CHECKS.containsKey(level.getServer()) || NationRoadStage.busy(level.getServer())) {
            source.sendFailure(Component.literal("Nation survey needs the Overworld and one survey at a time."));
            return 0;
        }
        BlockPos pos = BlockPos.containing(source.getPosition());
        ACTIVE.put(level.getServer(), new Survey(source,level,new Cell(pos.getX() >> 4,pos.getZ() >> 4),
            radius,new HashMap<>(),0,0,null));
        source.sendSuccess(() -> Component.literal("Surveying loaded chunks only and keeping observations for the next survey; no terrain or entities will be changed."), false);
        return 1;
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (!ENABLED) return;
        MinecraftServer server = event.getServer();
        Probe probe=PROBES.get(server);
        if(probe!=null&&probe.runner.tick(probe.level))PROBES.remove(server);
        tickRoad(server);
        Survey batch = ACTIVE.get(server);
        if (batch == null) return;
        if (batch.result != null) {
            if (!batch.result.isDone()) return;
            ACTIVE.remove(server);
            try {
                SurveyResult report=batch.result.join();
                Plan plan=report.plan;
                LATEST.put(batch.level, plan);
                batch.source.sendSuccess(() -> Component.literal((batch.radius==0?"Archive replay: "+batch.coverageCount+
                    " recorded chunks; ":"Surveyed "+batch.survey.size()+" loaded chunks this pass; "+
                    batch.coverageCount+" recorded in the region; ")+"placed no blocks. Suggested " + plan.places().size() + " sites, " +
                    plan.roads().size() + " regional corridors; missing capitals/towns: " +
                    plan.missingCapitals() + "/" + plan.missingTowns()), false);
                plan.places().forEach(site -> batch.source.sendSuccess(() -> Component.literal(site.id() + " " +
                    site.country() + " at x=" + (site.at().x() * 16 + 8) + " z=" + (site.at().z() * 16 + 8)), false));
                var low=report.lowestFooting;
                if(low!=null)batch.source.sendSuccess(()->Component.literal("Lowest dry, reasonably flat footing in sample: "+
                    (low.getKey().x()*16+8)+", "+low.getValue().elevation()+", "+(low.getKey().z()*16+8)),false);
                LogUtils.getLogger().info("[Nation Survey] fresh={}, region={}, mode={}, low={}, plan={}",
                    batch.survey.size(),batch.coverageCount,batch.radius==0?"archive":"local",low,plan);
            } catch (RuntimeException error) {
                LogUtils.getLogger().warn("Nation survey solver failed", error);
                batch.source.sendFailure(Component.literal("Nation survey failed without terrain edits."));
            }
            return;
        }
        int width = 2 * batch.radius + 1, end = Math.min(width * width, batch.cursor + SAMPLES_PER_TICK);
        for (int i = batch.cursor; i < end; i++) {
            Cell c = new Cell(batch.center.x() + i % width - batch.radius, batch.center.z() + i / width - batch.radius);
            if (!batch.level.getChunkSource().hasChunk(c.x(),c.z())) continue;
            batch.survey.put(c,sampleLoaded(batch.level,c));
        }
        CompletableFuture<SurveyResult> future = null;
        int coverageCount = 0;
        if (end == width * width) {
            var coverage = NationSurveyCoverage.get(batch.level);
            coverage.record(batch.survey);
            var snapshot = coverage.window(batch.center,batch.radius);
            coverageCount = snapshot.size();
            long seed = batch.level.getSeed();
            future = CompletableFuture.supplyAsync(() -> solve(snapshot,batch.center,seed));
        }
        ACTIVE.put(server,new Survey(batch.source,batch.level,batch.center,batch.radius,batch.survey,end,coverageCount,future));
    }

    private static Ground sampleLoaded(ServerLevel level, Cell cell) {
        int x0 = cell.x() * 16, z0 = cell.z() * 16;
        int centralY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x0+8,z0+8);
        int count = 0;
        for (int x : new int[]{2,5,8,11,14}) for (int z : new int[]{2,5,8,11,14}) {
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x0+x,z0+z);
            if (Math.abs(y-centralY) <= 3 && safe(level,new BlockPos(x0+x,y,z0+z))) count++;
        }
        BlockPos center = new BlockPos(x0+8,centralY,z0+8);
        return new Ground(centralY,count / 25d,level.getFluidState(center.below()).isEmpty(),safe(level,center));
    }

    private static boolean safe(ServerLevel level, BlockPos pos) {
        return level.getWorldBorder().isWithinBounds(pos) && pos.getY() > level.getMinBuildHeight()
            && pos.getY() < level.getMaxBuildHeight()-2 && level.getFluidState(pos.below()).isEmpty()
            && level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP)
            && level.getBlockState(pos).getCollisionShape(level,pos).isEmpty()
            && level.getBlockState(pos.above()).getCollisionShape(level,pos.above()).isEmpty()
            && level.getFluidState(pos).isEmpty() && level.getFluidState(pos.above()).isEmpty();
    }

    @SubscribeEvent public static void stop(ServerStoppingEvent event) {
        Probe probe=PROBES.remove(event.getServer());
        if(probe!=null)probe.runner.discard();
        RoadCheck check = CHECKS.remove(event.getServer());
        if (check != null && check.result != null) check.result.cancel(false);
        LATEST.keySet().removeIf(level -> level.getServer() == event.getServer());
        Survey survey = ACTIVE.remove(event.getServer());
        if (survey != null && survey.result != null) survey.result.cancel(false);
    }
}
