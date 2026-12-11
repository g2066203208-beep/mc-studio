package dev.realwalkers.worldgen;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.logging.LogUtils;
import dev.realwalkers.worldgen.NationLayoutPlanner.Cell;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Private QA: keep a bounded road survey across loaded windows. A result is not construction approval. */
@EventBusSubscriber(modid="realwalkers")
public final class NationRoadStage {
    private static final int MAX_AGE = 12_000;
    private static final int MAX_BATCH = 12;
    private static final Map<MinecraftServer,Stage> STAGES = new WeakHashMap<>();

    private record Corridor(List<Cell> cells,int x1,int z1,int x2,int z2) {}
    private record Batch(CommandSourceStack reply,LoadedRoadSurface collector,int requested) {}
    private record Solve(CommandSourceStack reply,CompletableFuture<Optional<List<RoadFootpath.Point>>> result) {}
    private static final class Stage {
        final ServerLevel level;
        final UUID owner;
        final Corridor route;
        final RoadSurfaceLedger ledger;
        Batch batch;
        Solve solve;
        Stage(ServerLevel level,UUID owner,Corridor route) {
            this.level=level;
            this.owner=owner;
            this.route=route;
            this.ledger=new RoadSurfaceLedger(route.cells,MAX_AGE);
        }
    }
    private NationRoadStage() {}

    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        if(!NationSurvey.ENABLED)return;
        event.getDispatcher().register(Commands.literal("nationroadstage")
            .requires(s->s.hasPermission(2)&&s.getPlayer()!=null&&!s.getServer().isDedicatedServer())
            .then(Commands.literal("begin")
                .then(Commands.literal("local").then(Commands.argument("east",IntegerArgumentType.integer(4,48))
                    .executes(c->begin(c.getSource(),local(c.getSource(),IntegerArgumentType.getInteger(c,"east"))))))
                .then(Commands.literal("regional").then(Commands.argument("index",IntegerArgumentType.integer(1))
                    .executes(c->begin(c.getSource(),regional(c.getSource(),IntegerArgumentType.getInteger(c,"index")))))))
            .then(Commands.literal("sample").then(Commands.argument("first",IntegerArgumentType.integer(1,96))
                .then(Commands.argument("count",IntegerArgumentType.integer(1,MAX_BATCH))
                    .executes(c->sample(c.getSource(),IntegerArgumentType.getInteger(c,"first"),IntegerArgumentType.getInteger(c,"count"))))))
            .then(Commands.literal("status").executes(c->status(c.getSource())))
            .then(Commands.literal("solve").executes(c->solve(c.getSource())))
            .then(Commands.literal("clear").executes(c->clear(c.getSource()))));
    }

    private static Corridor local(CommandSourceStack source,int east) {
        BlockPos pos=BlockPos.containing(source.getPosition());
        int x=pos.getX(),z=pos.getZ();
        var cells=new ArrayList<Cell>();
        for(int cx=x>>4;cx<=(x+east)>>4;cx++)cells.add(new Cell(cx,z>>4));
        return new Corridor(List.copyOf(cells),x,z,x+east,z);
    }

    private static Corridor regional(CommandSourceStack source,int index) {
        var cells=NationSurvey.regionalCells(source.getLevel(),index);
        if(cells.isEmpty())return null;
        Cell a=cells.getFirst(),b=cells.getLast();
        return new Corridor(cells,a.x()*16+8,a.z()*16+8,b.x()*16+8,b.z()*16+8);
    }

    private static int begin(CommandSourceStack source,Corridor route) {
        if(!source.getLevel().dimension().equals(Level.OVERWORLD))return reject(source,"Overworld only");
        if(STAGES.containsKey(source.getServer()))return reject(source,"a corridor is pinned; clear it first");
        if(route==null)return reject(source,"no such regional corridor; run nationplan first");
        try {
            STAGES.put(source.getServer(),new Stage(source.getLevel(),source.getPlayer().getUUID(),route));
        } catch(IllegalArgumentException e) {
            return reject(source,"invalid, oversized or non-contiguous corridor");
        }
        return tell(source,"Pinned "+route.cells.size()+" chunks. Sample loaded chunks by index; no blocks placed.");
    }

    static boolean busy(MinecraftServer server) {
        Stage stage=STAGES.get(server);
        return stage!=null&&(stage.batch!=null||stage.solve!=null);
    }

    private static Stage owned(CommandSourceStack source) {
        Stage s=STAGES.get(source.getServer());
        return s!=null&&s.level==source.getLevel()&&source.getPlayer()!=null&&s.owner.equals(source.getPlayer().getUUID())?s:null;
    }

    private static int sample(CommandSourceStack source,int first,int count) {
        Stage s=owned(source);
        if(s==null)return reject(source,"no corridor pinned here by you");
        if(busy(source.getServer())||NationSurvey.collectorBusy(source.getServer()))
            return reject(source,"another survey or search is active");
        if(first-1+count>s.route.cells.size())return reject(source,"sample range exceeds pinned corridor");
        s.batch=new Batch(source,new LoadedRoadSurface(s.route.cells.subList(first-1,first-1+count)),count);
        return tell(source,"Sampling slots "+first+" through "+(first+count-1)+"; no chunk tickets.");
    }

    private static int status(CommandSourceStack source) {
        Stage s=owned(source);
        if(s==null)return reject(source,"no corridor pinned here by you");
        return tell(source,coverage(s));
    }

    private static int clear(CommandSourceStack source) {
        Stage s=owned(source);
        if(s==null)return reject(source,"no corridor pinned here by you");
        if(busy(source.getServer()))return reject(source,"wait for the active operation");
        STAGES.remove(source.getServer());
        return tell(source,"Cleared the temporary survey. No blocks changed.");
    }

    private static int solve(CommandSourceStack source) {
        Stage s=owned(source);
        if(s==null)return reject(source,"no corridor pinned here by you");
        if(busy(source.getServer())||NationSurvey.collectorBusy(source.getServer()))
            return reject(source,"another survey or search is active");
        var snapshot=s.ledger.snapshot(s.level.getGameTime());
        if(snapshot.isEmpty())return reject(source,coverage(s)+" (incomplete or expired)");
        var terrain=snapshot.get();
        Corridor c=s.route;
        var a=terrain.at(c.x1,c.z1);
        var b=terrain.at(c.x2,c.z2);
        if(a.isEmpty()||b.isEmpty())return reject(source,"an endpoint lacks dry, safe footing");
        var start=new RoadFootpath.Point(c.x1,a.get().feetY(),c.z1);
        var end=new RoadFootpath.Point(c.x2,b.get().feetY(),c.z2);
        s.solve=new Solve(source,CompletableFuture.supplyAsync(()->RoadFootpath.refine(c.cells,start,end,terrain)));
        return tell(source,"Checking a continuous route on the frozen terrain survey.");
    }

    private static String coverage(Stage s) {
        var missing=s.ledger.missing(s.level.getGameTime());
        return "Fresh chunks "+(s.route.cells.size()-missing.size())+"/"+s.route.cells.size()
            +(missing.isEmpty()?"":"; missing "+missing.size()+" (first "+missing.getFirst().x()+","+missing.getFirst().z()+")");
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        Stage s=STAGES.get(event.getServer());
        if(s==null)return;
        if(event.getServer().getPlayerList().getPlayer(s.owner)==null) {
            stop(event.getServer());
            return;
        }
        if(s.batch!=null) {
            var batch=s.batch;
            try {
                if(!batch.collector.step(s.level))return;
                s.batch=null;
                batch.collector.appendCompleteTo(s.ledger,s.level.getGameTime());
                tell(batch.reply,"Sample accepted "+(batch.requested-batch.collector.missingChunks())
                    +"/"+batch.requested+". "+coverage(s)+".");
            } catch(RuntimeException e) {
                s.batch=null;
                LogUtils.getLogger().warn("Staged road sample failed",e);
                reject(batch.reply,"sampling error");
            }
        }
        if(s.solve!=null&&s.solve.result.isDone()) {
            Solve solve=s.solve;
            s.solve=null;
            try {
                var path=solve.result.join();
                if(path.isEmpty())reject(solve.reply,"no safe continuous walking path");
                else {
                    var p=path.get();
                    LogUtils.getLogger().info("[Nation Road Stage] walking_steps={}, path={}",p.size()-1,p);
                    tell(solve.reply,"Verified "+(p.size()-1)+" walking steps from the sampled terrain. No blocks placed.");
                }
            } catch(RuntimeException e) {
                LogUtils.getLogger().warn("Staged road solve failed",e);
                reject(solve.reply,"solver error");
            }
        }
    }

    @SubscribeEvent public static void stopping(ServerStoppingEvent event) { stop(event.getServer()); }
    private static void stop(MinecraftServer server) {
        Stage s=STAGES.remove(server);
        if(s!=null&&s.solve!=null)s.solve.result.cancel(false);
    }

    private static int tell(CommandSourceStack source,String detail) {
        source.sendSuccess(()->Component.literal("Road stage: "+detail),false);
        LogUtils.getLogger().info("[Nation Road Stage] {}",detail);
        return 1;
    }

    private static int reject(CommandSourceStack source,String detail) {
        source.sendFailure(Component.literal("Road stage: "+detail+"."));
        LogUtils.getLogger().info("[Nation Road Stage] rejected: {}",detail);
        return 0;
    }
}
