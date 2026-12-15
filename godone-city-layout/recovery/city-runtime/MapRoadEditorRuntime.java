package dev.realwalkers.city;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Main-thread, integrated-superflat editor. No path or data files, forced chunk loads, or external requests. */
@EventBusSubscriber(modid="aeroprobe")
public final class MapRoadEditorRuntime {
    private static final int SURVEY_PER_TICK=72, WRITE_PER_TICK=36;
    private static final IdentityHashMap<MinecraftServer,Job> JOBS=new IdentityHashMap<>();
    private static final BlockState PAVING=Blocks.COARSE_DIRT.defaultBlockState(); // canonical Godone surface, not elevated brick supports
    private record Column(BlockPos at, BlockState old, boolean shoulder){}
    private static final class Job {
        final UUID player; final Consumer<String> result; final int y; final List<BlockState> layers;
        final List<List<TradePavingPlan.Paver>> modules; final List<List<Column>> surveyed=new ArrayList<>();
        int scanModule,scanAt,buildModule,buildAt,writes,verifyModule,verifyAt,verified;
        Job(UUID p,Consumer<String> r,int y,List<BlockState> l,List<List<TradePavingPlan.Paver>> m){this.player=p;result=r;this.y=y;layers=l;modules=m;}
    }
    private static String refusal(MinecraftServer srv,ServerPlayer p) {
        if(p==null||srv.isDedicatedServer()||srv.getPlayerCount()!=1||p.serverLevel()!=srv.overworld()||!p.isCreative())
            return "仅当前单人原档的主世界创造模式可铺路。";
        if(!(srv.overworld().getChunkSource().getGenerator() instanceof FlatLevelSource))return "仅超平坦允许此铺路工具。";
        return null;
    }
    public static void submit(MinecraftServer srv,UUID owner,List<RoadSurfacePlanner.Point> snapshot,Consumer<String> result) {
        var points=List.copyOf(snapshot);
        srv.execute(()->{
            var p=srv.getPlayerList().getPlayer(owner);
            String refused=refusal(srv,p);
            if(refused!=null){result.accept(refused);return;}
            if(JOBS.containsKey(srv)){result.accept("已有一条路线正在检查或铺设。");return;}
            try{
                var level=srv.overworld(); var flat=(FlatLevelSource)level.getChunkSource().getGenerator();
                var layers=flat.settings().getLayers();
                if(layers.isEmpty()||layers.size()>16||layers.contains(null)){
                    result.accept("此自定义超平坦的地层不在安全白名单。");return;
                }
                var top=layers.getLast();
                if(!(top.is(Blocks.GRASS_BLOCK)||top.is(Blocks.DIRT)||top.is(Blocks.STONE)||top.is(Blocks.SAND)||top.is(Blocks.COARSE_DIRT))){
                    result.accept("此超平坦地表不允许自动替换。");return;
                }
                int y=level.getMinBuildHeight()+layers.size()-1;
                var modules=TradePavingPlan.modules(MapRoadEditorPlan.footprint(points,y));
                // Exact shape stays the same; group all references to the same chunk into one per-chunk work unit.
                var grouped=new LinkedHashMap<Long,List<TradePavingPlan.Paver>>();
                for(var m:modules)for(var item:m.pieces()){
                    var q=item.point(); grouped.computeIfAbsent(ChunkPos.asLong(q.x()>>4,q.z()>>4),k->new ArrayList<>()).add(item);
                }
                if(grouped.size()>96){result.accept("区块数量超出一次铺设的安全预算。");return;}
                var j=new Job(owner,result,y,List.copyOf(layers),List.copyOf(grouped.values()));
                for(var ignored:j.modules)j.surveyed.add(new ArrayList<>());
                JOBS.put(srv,j);result.accept("预检中：将验证全部路面、净空和实体，预检前不落块。");
            }catch(IllegalArgumentException ex){result.accept(ex.getMessage());}
        });
    }
    private static Column usable(MinecraftServer srv,Job j,TradePavingPlan.Paver v) {
        var level=srv.overworld();var q=v.point(); var p=new BlockPos(q.x(),j.y,q.z());
        if(!level.getWorldBorder().isWithinBounds(p))throw new IllegalStateException("道路超出世界边界: "+p.toShortString());
        LevelChunk chunk=level.getChunkSource().getChunkNow(q.x()>>4,q.z()>>4);
        if(chunk==null)throw new IllegalStateException("区块未加载，请走近之后重试: "+p.toShortString());
        if(chunk.getAllStarts().values().stream().anyMatch(s->s.isValid())||!chunk.getAllReferences().isEmpty())
            throw new IllegalStateException("现有结构被保护，不能铺设: "+p.toShortString());
        int lo=level.getMinBuildHeight();
        var expected=j.layers.getLast();
        var state=chunk.getBlockState(p);
        if(chunk.getBlockEntity(p)!=null||(!state.equals(expected)&&!state.equals(PAVING))||!state.getFluidState().isEmpty())
            throw new IllegalStateException("地表不是可替换的原生地层或已有同款道路: "+p.toShortString());
        for(int a=0;a<j.layers.size()-1;a++){
            var u=new BlockPos(q.x(),lo+a,q.z());
            if(!chunk.getBlockState(u).equals(j.layers.get(a))||chunk.getBlockEntity(u)!=null)
                throw new IllegalStateException("原生地层已改动，保护脚下现有设施: "+p.toShortString());
        }
        // Detect tall arches as well as the four-block clearance directly above the path.
        if(chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,q.x()&15,q.z()&15)>j.y)
            throw new IllegalStateException("道路上方已有建筑、植物或积水: "+p.toShortString());
        if(!level.getEntities(null,new AABB(q.x(),j.y,q.z(),q.x()+1,j.y+5,q.z()+1)).isEmpty())
            throw new IllegalStateException("有玩家、动物或物品挡路；移开后重试: "+p.toShortString());
        return new Column(p,state,v.shoulder());
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post e){
        var srv=e.getServer();var j=JOBS.get(srv);if(j==null)return;
        var player=srv.getPlayerList().getPlayer(j.player);
        try {
            String fail=refusal(srv,player);if(fail!=null)throw new IllegalStateException(fail);
            if(j.scanModule<j.modules.size()){
                int budget=SURVEY_PER_TICK;
                while(budget-->0&&j.scanModule<j.modules.size()){
                    var m=j.modules.get(j.scanModule);
                    j.surveyed.get(j.scanModule).add(usable(srv,j,m.get(j.scanAt++)));
                    if(j.scanAt==m.size()){j.scanModule++;j.scanAt=0;}
                }
                if(j.scanModule==j.modules.size())j.result.accept("预检通过，开始分区块铺设 5 格宽 Godone 商路。");
                return;
            }
            if(j.buildModule>=j.modules.size()){
                int budget=SURVEY_PER_TICK;
                while(budget-->0&&j.verifyModule<j.surveyed.size()){
                    var m=j.surveyed.get(j.verifyModule);var block=m.get(j.verifyAt++).at;
                    var chunk=srv.overworld().getChunkSource().getChunkNow(block.getX()>>4,block.getZ()>>4);
                    if(chunk==null||!chunk.getBlockState(block).equals(PAVING))
                        throw new IllegalStateException("回读未确认全线铺面，可能有区块离开加载或地面再被改动。");
                    j.verified++;
                    if(j.verifyAt==m.size()){j.verifyModule++;j.verifyAt=0;}
                }
                if(j.verifyModule<j.surveyed.size())return;
                JOBS.remove(srv);
                String s="铺设并回读通过：路面 "+j.verified+" 格，新增 "+j.writes+" 格，"+j.modules.size()+" 个区块。";
                com.mojang.logging.LogUtils.getLogger().info("GODONE_MAP_ROAD_LIVE_READBACK pavers={} placed={} chunks={} forced_chunk_load=false",j.verified,j.writes,j.modules.size());
                j.result.accept(s);player.displayClientMessage(Component.literal(s),false);return;
            }
            var m=j.modules.get(j.buildModule);var checked=j.surveyed.get(j.buildModule);
            int end=Math.min(m.size(),j.buildAt+WRITE_PER_TICK);
            // Validate the whole tick slice again immediately before changing any blocks.
            for(int k=j.buildAt;k<end;k++)if(!usable(srv,j,m.get(k)).old.equals(checked.get(k).old))
                throw new IllegalStateException("预检后路面已变化，已停止。");
            for(;j.buildAt<end;j.buildAt++){
                var at=checked.get(j.buildAt).at;
                if(!checked.get(j.buildAt).old.equals(PAVING)){
                    if(!srv.overworld().setBlock(at,PAVING,3))throw new IllegalStateException("世界拒绝写入，已停止。");
                    j.writes++;
                }
            }
            if(j.buildAt==m.size()){j.buildModule++;j.buildAt=0;}
        }catch(IllegalStateException ex){
            JOBS.remove(srv);String s="停止铺设（已写入 "+j.writes+" 格）："+ex.getMessage();
            j.result.accept(s); if(player!=null)player.displayClientMessage(Component.literal(s),false);
        }
    }
    @SubscribeEvent public static void stop(ServerStoppingEvent e){JOBS.remove(e.getServer());}
}
