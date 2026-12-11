package dev.realwalkers.worldgen;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.logging.LogUtils;
import dev.realwalkers.worldgen.NationLayoutPlanner.*;
import java.util.HashMap;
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

/** Opt-in, read-only world survey. Existing districts and world blocks are never overwritten. */
@EventBusSubscriber(modid="realwalkers")
public final class NationSurvey {
    public static final boolean ENABLED = Boolean.getBoolean("realwalkers.nationSurveyQa");
    private static final int SAMPLES_PER_TICK = 8;
    private static final Map<MinecraftServer, Survey> ACTIVE = new WeakHashMap<>();

    private record Survey(CommandSourceStack source, ServerLevel level, Cell center, int radius,
                          Map<Cell, Ground> survey, int cursor, int coverageCount, CompletableFuture<Plan> result) {}
    private NationSurvey() {}

    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        if (!ENABLED) return;
        event.getDispatcher().register(Commands.literal("nationplan")
            .requires(s -> s.hasPermission(2))
            .then(Commands.argument("radius_chunks", IntegerArgumentType.integer(24, 64))
                .executes(c -> start(c.getSource(), IntegerArgumentType.getInteger(c,"radius_chunks")))));
    }

    private static int start(CommandSourceStack source, int radius) {
        ServerLevel level = source.getLevel();
        if (!level.dimension().equals(Level.OVERWORLD) || ACTIVE.containsKey(level.getServer())) {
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
        Survey batch = ACTIVE.get(server);
        if (batch == null) return;
        if (batch.result != null) {
            if (!batch.result.isDone()) return;
            ACTIVE.remove(server);
            try {
                Plan plan = batch.result.join();
                batch.source.sendSuccess(() -> Component.literal("Surveyed " + batch.survey.size() +
                    " loaded chunks this pass; " + batch.coverageCount + " recorded in the region; placed no blocks. Suggested " + plan.places().size() + " sites, " +
                    plan.roads().size() + " regional corridors; missing capitals/towns: " +
                    plan.missingCapitals() + "/" + plan.missingTowns()), false);
                plan.places().forEach(site -> batch.source.sendSuccess(() -> Component.literal(site.id() + " " +
                    site.country() + " at x=" + (site.at().x() * 16 + 8) + " z=" + (site.at().z() * 16 + 8)), false));
                LogUtils.getLogger().info("[Nation Survey] fresh={}, region={}, plan={}", batch.survey.size(),batch.coverageCount,plan);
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
        CompletableFuture<Plan> future = null;
        int coverageCount = 0;
        if (end == width * width) {
            var coverage = NationSurveyCoverage.get(batch.level);
            coverage.record(batch.survey);
            var snapshot = coverage.window(batch.center,batch.radius);
            coverageCount = snapshot.size();
            long seed = batch.level.getSeed();
            future = CompletableFuture.supplyAsync(() -> NationLayoutPlanner.plan(snapshot,batch.center,Rules.firstRegion(),seed));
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
        Survey survey = ACTIVE.remove(event.getServer());
        if (survey != null && survey.result != null) survey.result.cancel(false);
    }
}
