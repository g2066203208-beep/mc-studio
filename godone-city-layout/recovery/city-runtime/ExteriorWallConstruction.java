package dev.realwalkers.city;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Main-thread writer for a full, preflighted single city wall. Never consumes an unchecked survey. */
final class ExteriorWallConstruction {
    public record BuildPlan(long seed,String status,List<CityChunkModules.Segment<ExteriorWallBuildPlan.Wall>> batches,List<CityPlanner.Point> ring,List<CityPlanner.Point> spans){}
    private record Progress(String status,int next,int matched,int placed){}
    private static final Gson JSON=new Gson();
    private final boolean preview;
    private BuildPlan plan;
    private Progress progress;
    private ChunkPos ticket;
    private int checkTick;
    private boolean halted;
    private Set<CityPlanner.Point> elevated=Set.of();
    private ExteriorWallConstruction(boolean preview){this.preview=preview;}
    static void register(boolean preview){
        var a=new ExteriorWallConstruction(preview);
        NeoForge.EVENT_BUS.addListener(a::tick);
        NeoForge.EVENT_BUS.addListener(a::stop);
    }
    private void release(ServerLevel level){
        if(ticket!=null){
            level.getChunkSource().removeRegionTicket(ExteriorWallTerrain.SURVEY,ticket,0,ticket);
            ticket=null;
        }
    }
    private void stop(ServerStoppingEvent e) {release(e.getServer().overworld());plan=null;progress=null;halted=false;elevated=Set.of();}
    private static boolean soft(BlockState b){
        // Explicit natural ground cover only; don't remove containers, trunks, doorways, fluid or other builds.
        return b.isAir()||b.is(Blocks.SHORT_GRASS)||b.is(Blocks.FERN)||b.is(Blocks.SNOW)||
            b.is(net.minecraft.tags.BlockTags.SMALL_FLOWERS)||b.is(net.minecraft.tags.BlockTags.LEAVES)||
            b.is(Blocks.TALL_GRASS)||b.is(Blocks.LARGE_FERN)||b.is(Blocks.VINE)||b.is(Blocks.PEONY)||
            b.is(Blocks.ROSE_BUSH)||b.is(Blocks.LILAC)||b.is(Blocks.SUNFLOWER)||
            b.is(Blocks.BROWN_MUSHROOM)||b.is(Blocks.RED_MUSHROOM);
    }
    private static BlockState wanted(ExteriorWallBuildPlan.Wall w,int y){
        int rise=y-w.baseY();
        if(w.gateway())return Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
        if(rise<=2||y==w.topY()||Math.floorMod(w.point().x()+w.point().z(),8)==0)
            return Blocks.COBBLESTONE.defaultBlockState();
        return Blocks.SPRUCE_PLANKS.defaultBlockState();
    }
    private static int bottom(ExteriorWallBuildPlan.Wall w){
        return w.gateway()?w.baseY()+4:w.baseY();
    }
    private static void validate(ServerLevel level,BuildPlan p,CityPlanner.Plan area){
        if(p.seed()!=level.getSeed()||area.seed()!=p.seed()||!p.status().equals("DESIGN_READY")||
            p.batches().isEmpty()||p.batches().size()>512||area.cities().size()!=1)throw new IllegalArgumentException("wrong or incomplete plan");
        var owned=area.cities().getFirst().cells().stream().map(CityPlanner.Cell::point)
            .collect(java.util.stream.Collectors.toSet());
        var legal=ExteriorWallModules.outline(owned).orElseThrow();
        if(!legal.hasCompleteLegalInterior())throw new IllegalArgumentException("territory has holes");
        var wall=new HashMap<CityPlanner.Point,ExteriorWallBuildPlan.Wall>();int gates=0;
        for(var b:p.batches())for(var w:b.pieces()){
            var pt=w.point();var k=new CityPlanner.Point(pt.x()>>4,pt.z()>>4);
            if(!owned.contains(k)||!b.chunk().equals(k)||w.baseY()<level.getMinBuildHeight()||
                w.topY()>=level.getMaxBuildHeight()||w.topY()-w.baseY()<(w.gateway()?4:3)||w.topY()-w.baseY()>14||
                wall.putIfAbsent(pt,w)!=null)throw new IllegalArgumentException("wall leaves territory, overlaps or has malformed grade");
            if(w.gateway())gates++;
        }
        if(wall.size()<500||wall.size()>6400||gates!=5||p.ring()==null||
            p.ring().size()!=wall.size()||!new HashSet<>(p.ring()).equals(wall.keySet()))
            throw new IllegalArgumentException("invalid external wall size, circuit or gate");
        // The approved wall is a single simple cycle, not a connected spur or an improvised inner loop.
        var rim=new HashMap<CityPlanner.Point,Integer>();var border=new ArrayDeque<CityPlanner.Point>();
        for(var f:legal.orderedExterior())for(int i=0;i<16;i++){
            var q0=f.blockAt(i,1);
            if(rim.putIfAbsent(q0,1)==null)border.add(q0);
        }
        while(!border.isEmpty()){
            var q0=border.remove();int dist=rim.get(q0);
            if(dist>=16)continue;
            for(var direction:CityPlanner.Side.values()){
                var n=direction.from(q0);
                if(owned.contains(new CityPlanner.Point(n.x()>>4,n.z()>>4))&&rim.putIfAbsent(n,dist+1)==null)border.add(n);
            }
        }
        var span=p.spans()==null?Set.<CityPlanner.Point>of():Set.copyOf(p.spans());
        if(!wall.keySet().containsAll(span)||span.size()>64)throw new IllegalArgumentException("invalid raised spans");
        int consecutive=0;
        int start=0;while(start<p.ring().size()&&span.contains(p.ring().get(start)))start++;
        for(int j=0;j<p.ring().size();j++){
            int i=(start+j)%p.ring().size();
            var a=p.ring().get(i);var b=p.ring().get((i+1)%p.ring().size());
            consecutive=span.contains(a)?consecutive+1:0;
            if(consecutive>4)throw new IllegalArgumentException("unanchored wall span");
            var aw=wall.get(a);var bw=wall.get(b);
            if(Math.max(bottom(aw),bottom(bw))>Math.min(aw.topY(),bw.topY()))
                throw new IllegalArgumentException("vertical gap between wall columns");
            if(!rim.containsKey(a)||Math.abs(a.x()-b.x())+Math.abs(a.z()-b.z())!=1)
                throw new IllegalArgumentException("wall ring broken or outside the surveyed edge band");
            boolean interior=true;
            for(var direction:CityPlanner.Side.values()){
                var n=direction.from(a);
                if(!owned.contains(new CityPlanner.Point(n.x()>>4,n.z()>>4)))interior=false;
            }
            if(!interior)throw new IllegalArgumentException("wall must be inside the outer boundary");
        }
        var seen=new HashSet<CityPlanner.Point>();var q=new ArrayDeque<CityPlanner.Point>();var first=wall.keySet().iterator().next();
        seen.add(first);q.add(first);
        while(!q.isEmpty()){
            var x=q.remove();var a=wall.get(x);
            for(var d:CityPlanner.Side.values()){
                var next=d.from(x);var b=wall.get(next);
                if(b==null)continue;
                if(seen.add(next))q.add(next);
            }
        }
        if(seen.size()!=wall.size())throw new IllegalArgumentException("wall has gaps");
    }
    private void tick(ServerTickEvent.Post e){
        var s=e.getServer();
        if(halted||s.getPlayerCount()==0||s.getTickCount()%4!=0||(preview&&!CityStartupAdapter.isCanonicalWorld(s)))return;
        var level=s.overworld();
        var data=s.getWorldPath(LevelResource.ROOT).resolve("data");
        var src=data.resolve("godone-villager-exterior-wall-build-v1.json");
        var checkpoint=data.resolve("godone-villager-exterior-wall-build-progress-v1.json");
        try{
            if(plan==null){
                if(!Files.isRegularFile(src)||Files.size(src)>2_000_000)return;
                var territory=data.resolve("godone-villager-cohesive-territory-v3.json");
                var record=JsonParser.parseString(Files.readString(territory)).getAsJsonObject();
                var candidate=JSON.fromJson(Files.readString(src),BuildPlan.class);
                validate(level,candidate,JSON.fromJson(record.get("plan"),CityPlanner.Plan.class));
                plan=candidate;
                elevated=candidate.spans()==null?Set.of():Set.copyOf(candidate.spans());
                progress=Files.isRegularFile(checkpoint)?JSON.fromJson(Files.readString(checkpoint),Progress.class):
                    new Progress("CHECKING",0,0,0);
                if(progress.status().equals("COMPLETE")){publishFinishedOutline(data,plan);halted=true;return;}
                // Disk progress may lead the game chunk flush after a process interruption.
                // Recheck/replay every idempotent module on restart, never skip unflushed blocks.
                progress=new Progress("CHECKING",0,0,0);
            }
            if(s.getCurrentSmoothedTickTime()>65){if(ticket!=null&&s.getTickCount()-checkTick>=180)release(level);return;}
            boolean checking=progress.status().equals("CHECKING");
            if(progress.next()>=plan.batches().size()){
                if(!checking){
                    // Complete is published only after native level files have flushed.
                    s.saveEverything(false,true,true);
                }
                progress=new Progress(checking?"BUILDING":"COMPLETE",0,progress.matched(),progress.placed());
                save(checkpoint,progress);
                if(!checking){
                    publishFinishedOutline(data,plan);halted=true;
                    LogUtils.getLogger().info("GODONE_EXTERIOR_WALL_COMPLETE modules={} placed={}",plan.batches().size(),progress.placed());
                }
                return;
            }
            var batch=plan.batches().get(progress.next());
            var cc=level.getChunkSource();
            var chunk=cc.getChunkNow(batch.chunk().x(),batch.chunk().z());
            if(chunk==null){
                if(ticket==null||s.getTickCount()-checkTick>=180){
                    release(level);ticket=new ChunkPos(batch.chunk().x(),batch.chunk().z());checkTick=s.getTickCount();
                    cc.addRegionTicket(ExteriorWallTerrain.SURVEY,ticket,0,ticket);
                }
                return;
            }
            int matched=0,placed=0;
            for(var w:batch.pieces()){
                var p=w.point();
                var support=chunk.getBlockState(new BlockPos(p.x(),w.baseY()-1,p.z()));
                if(elevated.contains(p)){
                    if(!support.isAir())throw new IllegalStateException("raised wall lost its air buffer over water");
                }else if(support.isAir()||!support.getFluidState().isEmpty())
                    throw new IllegalStateException("wall lost dry support");
                if(w.gateway())for(int y=w.baseY();y<bottom(w);y++){
                    var state=chunk.getBlockState(new BlockPos(p.x(),y,p.z()));
                    if(!soft(state)||!state.getFluidState().isEmpty())throw new IllegalStateException("gateway clearance changed");
                }
                for(int y=bottom(w);y<=w.topY();y++){
                    var pos=new BlockPos(p.x(),y,p.z());
                    var live=chunk.getBlockState(pos);var target=wanted(w,y);
                    if(live.equals(target)){matched++;continue;}
                    if(!soft(live)||!live.getFluidState().isEmpty()||chunk.getBlockEntity(pos)!=null)
                        throw new IllegalStateException("wall would touch a protected block in module "+progress.next());
                }
            }
            if(!checking)for(var w:batch.pieces()){
                var p=w.point();
                for(int y=bottom(w);y<=w.topY();y++){
                    var pos=new BlockPos(p.x(),y,p.z());var target=wanted(w,y);
                    if(!chunk.getBlockState(pos).equals(target)&&level.setBlock(pos,target,3))placed++;
                }
            }
            progress=new Progress(progress.status(),progress.next()+1,progress.matched()+matched,progress.placed()+placed);
            save(checkpoint,progress);release(level);
        }catch(Exception ex){
            release(level);halted=true;
            LogUtils.getLogger().warn("GODONE_EXTERIOR_WALL_STOP {} after validated modules only",ex.getMessage());
        }
    }
    private static void publishFinishedOutline(Path dir,BuildPlan p)throws java.io.IOException {
        var index=new HashMap<CityPlanner.Point,ExteriorWallBuildPlan.Wall>();
        for(var m:p.batches())for(var w:m.pieces())index.put(w.point(),w);
        var ring=p.ring().stream().map(q->{var w=index.get(q);
            return Map.of("x",q.x(),"z",q.z(),"y",w.baseY()-1,"gate",w.gateway());}).toList();
        CityStartupAdapter.publish(dir.resolve("godone-villager-exterior-wall-v1.json"),
            JSON.toJson(Map.of("status","COMPLETE","plan",Map.of("rim",ring))));
    }
    private static void save(Path file,Progress p)throws java.io.IOException{
        var tmp=Files.createTempFile(file.getParent(),"godone-wall-",".tmp");
        try {
            Files.writeString(tmp,JSON.toJson(p));
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
    }
}
