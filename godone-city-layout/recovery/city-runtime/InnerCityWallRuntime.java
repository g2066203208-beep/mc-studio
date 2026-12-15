package dev.realwalkers.city;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.Files;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Builds a single, terrain-following enclosure in the founding city; no grading, roads or interior works. */
final class InnerCityWallRuntime {
    private static final Gson JSON=new Gson();
    private record Work(InnerCityWall.Plan plan,int cursor,String status){}
    private final boolean preview;
    private Work work;
    private boolean read;
    private int lastSurvey=-400;
    private InnerCityWallRuntime(boolean preview){this.preview=preview;}
    static void register(boolean preview){
        var a=new InnerCityWallRuntime(preview);
        NeoForge.EVENT_BUS.addListener(a::tick);
        NeoForge.EVENT_BUS.addListener(a::stop);
    }
    private void stop(ServerStoppingEvent e){read=false;work=null;lastSurvey=-400;}
    private static InnerCityWall.Ground sample(ServerLevel l,int x,int z){
        var chunk=l.getChunkSource().getChunkNow(x>>4,z>>4);
        if(chunk==null)return null;
        int y=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x&15,z&15);
        if(y<l.getMinBuildHeight()||y+6>=l.getMaxBuildHeight())return null;
        var p=new BlockPos(x,y,z);
        var g=chunk.getBlockState(p);
        boolean natural=g.is(Blocks.GRASS_BLOCK)||g.is(Blocks.DIRT)||g.is(Blocks.COARSE_DIRT)||
            g.is(Blocks.STONE)||g.is(Blocks.GRAVEL)||g.is(Blocks.SAND)||g.is(Blocks.PODZOL)||g.is(Blocks.GRANITE)||g.is(Blocks.DIORITE)||g.is(Blocks.ANDESITE)||g.is(Blocks.SNOW_BLOCK)||g.is(net.minecraft.tags.BlockTags.COAL_ORES)||g.is(net.minecraft.tags.BlockTags.IRON_ORES);
        if(!natural||!g.getFluidState().isEmpty())return new InnerCityWall.Ground(y,false);
        for(int dy=1;dy<=6;dy++){
            var b=chunk.getBlockState(p.above(dy));
            if(!b.isAir()&&!soft(b))return new InnerCityWall.Ground(y,false);
        }
        return new InnerCityWall.Ground(y,true);
    }
    private static boolean soft(net.minecraft.world.level.block.state.BlockState b){
        return b.is(Blocks.SHORT_GRASS)||b.is(Blocks.FERN)||b.is(Blocks.SNOW)||b.is(net.minecraft.tags.BlockTags.SMALL_FLOWERS)||b.is(net.minecraft.tags.BlockTags.LEAVES);
    }
    private static boolean clear(ServerLevel l,InnerCityWall.Column c) {
        var chunk=l.getChunkSource().getChunkNow(c.x()>>4,c.z()>>4);
        if(chunk==null)return false;
        for(int dy=1;dy<=6;dy++) {
            var b=chunk.getBlockState(new BlockPos(c.x(),c.y()+dy,c.z()));
            if(!b.isAir()&&!soft(b)&&!b.is(Blocks.COBBLESTONE)&&!b.is(Blocks.SPRUCE_PLANKS)&&!b.is(Blocks.SPRUCE_FENCE))return false;
        }
        return true;
    }
    private void tick(ServerTickEvent.Post e){
        var s=e.getServer();
        if(s.getPlayerCount()==0||s.getTickCount()%5!=0||s.getCurrentSmoothedTickTime()>55||
                (preview&&!CityStartupAdapter.isCanonicalWorld(s)))return;
        var l=s.overworld();
        var dir=s.getWorldPath(LevelResource.ROOT).resolve("data");
        var file=dir.resolve("godone-villager-inner-wall-v1.json");
        try{
            if(!read){ if(Files.isRegularFile(file))work=JSON.fromJson(Files.readString(file),Work.class); read=true; }
            if(work==null){
                if(s.getTickCount()-lastSurvey<200)return;
                lastSurvey=s.getTickCount();
                var outer=dir.resolve("godone-villager-pastoral-boundary-v2.json");
                if(!Files.isRegularFile(outer))return;
                var p=JSON.fromJson(JsonParser.parseString(Files.readString(outer)).getAsJsonObject().get("plan"),CityPlanner.Plan.class);
                if(p.seed()!=l.getSeed()||p.cities().size()!=1)return;
                var city=p.cities().getFirst();
                var core=city.anchor();
                var allowed=new HashSet<CityPlanner.Point>();
                for(var c:city.cells())if(c.use()!=CityPlanner.Use.WATER_RESERVE&&c.use()!=CityPlanner.Use.WOODLAND_RESERVE)allowed.add(c.point());
                var cache=new HashMap<Long,InnerCityWall.Ground>();
                var layout=InnerCityWall.plan(core.x()*16+8,core.z()*16+8,allowed::contains,
                    (x,z)->cache.computeIfAbsent(((long)x<<32)|(z&0xffffffffL),k->{ var g=sample(l,x,z);return g==null?new InnerCityWall.Ground(0,false):g; }));
                if(layout.isEmpty())return;
                var plan=layout.orElseThrow();
                // Keep neighboring wall columns together and batch at chunk boundaries.
                var ordered=CityChunkModules.partition(plan.rim(),InnerCityWall.Column::x,InnerCityWall.Column::z)
                    .stream().flatMap(module->module.pieces().stream()).toList();
                work=new Work(new InnerCityWall.Plan(plan.x(),plan.z(),plan.width(),plan.depth(),ordered),0,"BUILDING");
                write(file,work);
                LogUtils.getLogger().info("GODONE_INNER_WALL_PLAN width={} depth={} rim={} interior_holes=0",work.plan.width(),work.plan.depth(),work.plan.rim().size());
                return;
            }
            if(!work.status.equals("BUILDING"))return;
            int end=work.cursor;
            var start=work.plan.rim().get(work.cursor);
            while(end<work.plan.rim().size()&&end-work.cursor<16){
                var c=work.plan.rim().get(end);
                if((c.x()>>4)!=(start.x()>>4)||(c.z()>>4)!=(start.z()>>4))break;
                end++;
            }
            for(int i=work.cursor;i<end;i++){
                var c=work.plan.rim().get(i);
                if(!clear(l,c))return;
            }
            for(int i=work.cursor;i<end;i++){
                var c=work.plan.rim().get(i);
                for(int dy=c.gate()?5:1;dy<=(c.gate()?6:5);dy++){
                    var pos=new BlockPos(c.x(),c.y()+dy,c.z());
                    var material=dy<=2?Blocks.COBBLESTONE:dy==5&&!c.gate()?Blocks.SPRUCE_FENCE:Blocks.SPRUCE_PLANKS;
                    var block=l.getBlockState(pos);
                    if(block.isAir()||soft(block))l.setBlock(pos,material.defaultBlockState(),3);
                }
            }
            work=new Work(work.plan,end,end==work.plan.rim().size()?"COMPLETE":"BUILDING");
            write(file,work);
            if(work.status.equals("COMPLETE"))LogUtils.getLogger().info("GODONE_INNER_WALL_COMPLETE rim_columns={} gate_width=5",end);
        }catch(Exception ex){lastSurvey=s.getTickCount();LogUtils.getLogger().warn("Godone inner wall stopped before further construction",ex);}
    }
    private static void write(java.nio.file.Path file,Work work)throws java.io.IOException{
        var tmp=Files.createTempFile(file.getParent(),"godone-inner-wall-",".tmp");
        try{
            Files.writeString(tmp,JSON.toJson(work));
            Files.move(tmp,file,java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
    }
}
