package dev.realwalkers.city;

import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Actual terrain survey, one temporary live chunk ticket at a time. Never places unsurveyed walls. */
final class ExteriorWallTerrain {
    static final TicketType<ChunkPos> SURVEY=TicketType.create("godone_exterior_wall_survey",
        Comparator.comparingLong(ChunkPos::toLong),200);
    record Footprint(String status,long seed,List<CityChunkModules.Segment<CityPlanner.Point>> modules,int holes,CityPlanner.Edge gate){}
    record Column(CityPlanner.Point point,int groundY,boolean water,int overheadObstacles){}
    record SurfaceModule(CityPlanner.Point chunk,List<Column> columns){}
    private static final Gson JSON=new Gson();
    private final boolean preview;
    private Footprint footprint;
    private int next;
    private int requestTick;
    private ChunkPos ticket;
    private final List<SurfaceModule> ready=new ArrayList<>();
    private ExteriorWallTerrain(boolean preview){this.preview=preview;}
    static void register(boolean preview){
        var a=new ExteriorWallTerrain(preview);
        NeoForge.EVENT_BUS.addListener(a::tick);
        NeoForge.EVENT_BUS.addListener(a::stop);
    }
    private void release(ServerLevel level){
        if(ticket==null)return;
        level.getChunkSource().removeRegionTicket(SURVEY,ticket,0,ticket);
        ticket=null;
    }
    private void stop(ServerStoppingEvent e){
        release(e.getServer().overworld());footprint=null;ready.clear();next=0;
    }
    private void tick(ServerTickEvent.Post e){
        var server=e.getServer();var level=server.overworld();
        if(server.getTickCount()%10!=0||server.getPlayerCount()==0||(preview&&!CityStartupAdapter.isCanonicalWorld(server)))return;
        var dir=server.getWorldPath(LevelResource.ROOT).resolve("data");
        var output=dir.resolve("godone-villager-exterior-wall-surface-v1.json");
        if(Files.isRegularFile(output))return;
        try{
            if(footprint==null){
                var f=dir.resolve("godone-villager-exterior-wall-footprint-v1.json");
                if(!Files.isRegularFile(f)||Files.size(f)>1_000_000)return;
                var d=JSON.fromJson(Files.readString(f),Footprint.class);
                if(!"FOOTPRINT_ONLY".equals(d.status)||d.seed!=level.getSeed()||d.holes!=0||d.modules.isEmpty())return;
                footprint=d;
            }
            if(next>=footprint.modules.size()){
                var height=new HashMap<CityPlanner.Point,Column>();
                for(var module:ready)for(var c:module.columns)height.put(c.point,c);
                long wet=height.values().stream().filter(Column::water).count();
                long obstacles=height.values().stream().filter(c->c.overheadObstacles>0).count();
                long abrupt=height.values().stream().filter(c->Arrays.stream(CityPlanner.Side.values()).anyMatch(d->{
                    var n=height.get(d.from(c.point));return n!=null&&Math.abs(n.groundY-c.groundY)>3;
                })).count();
                var design=ExteriorWallBuildPlan.design(footprint.modules,height.values().stream().map(c->
                    new ExteriorWallBuildPlan.Surface(c.point,c.groundY,!c.water,c.overheadObstacles==0)).toList(),footprint.gate);
                CityStartupAdapter.publish(output,JSON.toJson(Map.of("status","SURVEY_ONLY","seed",level.getSeed(),
                    "waterColumns",wet,"obstructedColumns",obstacles,"steepColumns",abrupt,"modules",ready,"design",design)));
                LogUtils.getLogger().info("GODONE_OUTER_WALL_SURFACE modules={} wet={} blocked={} steep={} no_block_writes=true",next,wet,obstacles,abrupt);
                return;
            }
            if(server.getCurrentSmoothedTickTime()>55){if(ticket!=null&&server.getTickCount()-requestTick>=180)release(level);return;}
            var module=footprint.modules.get(next);var key=module.chunk();
            var chunk=level.getChunkSource().getChunkNow(key.x(),key.z());
            if(chunk==null){
                if(ticket==null||server.getTickCount()-requestTick>=180){
                    release(level);ticket=new ChunkPos(key.x(),key.z());requestTick=server.getTickCount();
                    level.getChunkSource().addRegionTicket(SURVEY,ticket,0,ticket);
                }
                return;
            }
            var cols=new ArrayList<Column>();
            for(var p:module.pieces()){
                if((p.x()>>4)!=key.x()||(p.z()>>4)!=key.z())throw new IllegalArgumentException("Invalid exterior module");
                int y=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,p.x()&15,p.z()&15);
                var base=new BlockPos(p.x(),y,p.z());
                boolean water=!chunk.getBlockState(base).getFluidState().isEmpty();
                int blockers=0;
                for(int dy=1;dy<=6;dy++){
                    var b=chunk.getBlockState(base.above(dy));
                    if(!b.isAir()&&!b.canBeReplaced())blockers++;
                }
                cols.add(new Column(p,y,water,blockers));
            }
            ready.add(new SurfaceModule(key,List.copyOf(cols)));next++;release(level);
        }catch(Exception ex){
            release(level);LogUtils.getLogger().warn("Godone external wall survey could not validate its terrain",ex);
        }
    }
}
