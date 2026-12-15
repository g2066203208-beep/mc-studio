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
    public record BuildPlan(long seed,String status,List<CityChunkModules.Segment<ExteriorWallBuildPlan.Wall>> batches,List<CityPlanner.Point> ring,List<CityPlanner.Point> spans,List<CityChunkModules.Segment<OldBlock>> retire){}
    public record OldBlock(int x,int y,int z,String expected){}
    private record Progress(String status,int next,int matched,int placed){}
    private static final Gson JSON=new Gson();
    private final boolean preview;
    private final boolean mechanical;
    private BuildPlan plan;
    private Progress progress;
    private ChunkPos ticket;
    private int checkTick;
    private boolean halted;
    private Set<CityPlanner.Point> elevated=Set.of();
    private Map<BlockPos,BlockState> previous=Map.of();
    private boolean revision;
    private ExteriorWallConstruction(boolean preview,boolean mechanical){this.preview=preview;this.mechanical=mechanical;}
    static void register(boolean preview){
        for(boolean secondary:new boolean[]{false,true}){
            var a=new ExteriorWallConstruction(preview,secondary);
            NeoForge.EVENT_BUS.addListener(a::tick);
            NeoForge.EVENT_BUS.addListener(a::stop);
        }
    }
    private void release(ServerLevel level){
        if(ticket!=null){
            level.getChunkSource().removeRegionTicket(ExteriorWallTerrain.SURVEY,ticket,0,ticket);
            ticket=null;
        }
    }
    private void stop(ServerStoppingEvent e) {release(e.getServer().overworld());plan=null;progress=null;halted=false;elevated=Set.of();previous=Map.of();revision=false;}
    private static boolean soft(BlockState b){
        // Explicit natural ground cover only; don't remove containers, trunks, doorways, fluid or other builds.
        return b.isAir()||b.is(Blocks.SHORT_GRASS)||b.is(Blocks.FERN)||b.is(Blocks.SNOW)||
            b.is(net.minecraft.tags.BlockTags.SMALL_FLOWERS)||b.is(net.minecraft.tags.BlockTags.LEAVES)||
            b.is(Blocks.TALL_GRASS)||b.is(Blocks.LARGE_FERN)||b.is(Blocks.VINE)||b.is(Blocks.PEONY)||
            b.is(Blocks.ROSE_BUSH)||b.is(Blocks.LILAC)||b.is(Blocks.SUNFLOWER)||
            b.is(Blocks.BROWN_MUSHROOM)||b.is(Blocks.RED_MUSHROOM);
    }
    static BlockState wanted(ExteriorWallBuildPlan.Wall w,int y){
        int rise=y-w.baseY();
        if(w.gateway())return Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
        if(rise<=2||y==w.topY()||Math.floorMod(w.point().x()+w.point().z(),8)==0)
            return Blocks.COBBLESTONE.defaultBlockState();
        return Blocks.SPRUCE_PLANKS.defaultBlockState();
    }
    private static BlockState registered(String id){
        var key=net.minecraft.resources.ResourceLocation.parse(id);
        var registry=net.minecraft.core.registries.BuiltInRegistries.BLOCK;
        if(!registry.containsKey(key)) throw new IllegalStateException("Missing Create wall material: "+id);
        return registry.get(key).defaultBlockState();
    }
    private BlockState targetState(ExteriorWallBuildPlan.Wall w,int y){
        if(!mechanical)return wanted(w,y);
        var appearance=CityAppearance.MECHANICAL;
        if(w.gateway()||y==w.topY())return registered(appearance.trim);
        int rise=y-w.baseY();
        return registered(rise<=1||Math.floorMod(w.point().x()+w.point().z(),8)==0?appearance.foundation:appearance.wall);
    }
    static int bottom(ExteriorWallBuildPlan.Wall w){
        return w.gateway()?w.baseY()+4:w.baseY();
    }
    private void validate(ServerLevel level,BuildPlan p,CityPlanner.Plan area){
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
            if(consecutive>(mechanical?16:4))throw new IllegalArgumentException("unanchored wall span");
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
    private static BlockState oldMaterial(String name) {
        return switch(name){
            case "cobblestone"->Blocks.COBBLESTONE.defaultBlockState();
            case "spruce_planks"->Blocks.SPRUCE_PLANKS.defaultBlockState();
            case "stripped_spruce_log"->Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
            default->throw new IllegalArgumentException("not a Godone wall material");
        };
    }
    private static Map<BlockPos,BlockState> oldVolume(BuildPlan old) {
        var m=new HashMap<BlockPos,BlockState>();
        for(var batch:old.batches())for(var w:batch.pieces())for(int y=bottom(w);y<=w.topY();y++)
            m.put(new BlockPos(w.point().x(),y,w.point().z()),wanted(w,y));
        return Map.copyOf(m);
    }
    private boolean canSwap(BlockPos p,BlockState live){
        return soft(live)||mechanical&&live.is(net.minecraft.tags.BlockTags.LOGS)||revision&&(live.equals(previous.get(p))||live.is(net.minecraft.tags.BlockTags.LOGS)||live.is(Blocks.DEAD_BUSH));
    }
    private void tick(ServerTickEvent.Post e){
        var s=e.getServer();
        if(halted||s.getPlayerCount()==0||s.getTickCount()%4!=0||(preview&&!CityStartupAdapter.isCanonicalWorld(s)))return;
        var level=s.overworld();
        var data=s.getWorldPath(LevelResource.ROOT).resolve("data");
        var original=data.resolve(mechanical?"godone-mechanical-exterior-wall-build-v1.json":"godone-villager-exterior-wall-build-v1.json");
        var revised=data.resolve("godone-villager-exterior-wall-regular-build-v1.json");
        boolean useRevision=!mechanical&&Files.isRegularFile(revised);
        var src=useRevision?revised:original;
        var checkpoint=data.resolve(mechanical?"godone-mechanical-exterior-wall-progress-v1.json":useRevision?"godone-villager-exterior-wall-regular-progress-v1.json":"godone-villager-exterior-wall-build-progress-v1.json");
        try{
            if(plan==null){
                if(!Files.isRegularFile(src)||Files.size(src)>2_000_000)return;
                var territory=data.resolve(mechanical?"godone-mechanical-cohesive-territory-v1.json":"godone-villager-cohesive-territory-v3.json");
                if(mechanical){
                    for(var id:List.of(CityAppearance.MECHANICAL.foundation,CityAppearance.MECHANICAL.wall,CityAppearance.MECHANICAL.trim))registered(id);
                    var nativeClaim=JSON.fromJson(JsonParser.parseString(Files.readString(data.resolve("godone-villager-cohesive-territory-v3.json"))).getAsJsonObject().get("plan"),CityPlanner.Plan.class);
                    var occupied=nativeClaim.cities().getFirst().cells().stream().map(CityPlanner.Cell::point).collect(java.util.stream.Collectors.toSet());
                    var secondary=JSON.fromJson(JsonParser.parseString(Files.readString(territory)).getAsJsonObject().get("plan"),CityPlanner.Plan.class);
                    if(secondary.cities().size()!=1||!secondary.cities().getFirst().id().equals("mechanical_industry")||
                       secondary.cities().getFirst().cells().stream().anyMatch(c->occupied.contains(c.point())))
                        throw new IllegalArgumentException("Mechanical territory is invalid or overlaps the first city");
                }
                var record=JsonParser.parseString(Files.readString(territory)).getAsJsonObject();
                var candidate=JSON.fromJson(Files.readString(src),BuildPlan.class);
                validate(level,candidate,JSON.fromJson(record.get("plan"),CityPlanner.Plan.class));
                plan=candidate;revision=useRevision;
                if(revision){
                    previous=oldVolume(JSON.fromJson(Files.readString(original),BuildPlan.class));
                    if(candidate.retire()==null||candidate.retire().size()>256)throw new IllegalArgumentException("missing old-wall diff");
                    var newVolume=oldVolume(candidate);
                    for(var m:candidate.retire())for(var b:m.pieces()){
                        var pos=new BlockPos(b.x(),b.y(),b.z());
                        if((b.x()>>4)!=m.chunk().x()||(b.z()>>4)!=m.chunk().z()||
                            !oldMaterial(b.expected()).equals(previous.get(pos))||newVolume.containsKey(pos))
                            throw new IllegalArgumentException("old-wall diff would touch an unrelated or new block");
                    }
                }
                elevated=candidate.spans()==null?Set.of():Set.copyOf(candidate.spans());
                progress=Files.isRegularFile(checkpoint)?JSON.fromJson(Files.readString(checkpoint),Progress.class):
                    new Progress("CHECKING",0,0,0);
                if(progress.status().equals("COMPLETE")){publishFinishedOutline(data,plan,revision);halted=true;return;}
                // Disk progress may lead the game chunk flush after a process interruption.
                // Recheck/replay every idempotent module on restart, never skip unflushed blocks.
                progress=new Progress("CHECKING",0,0,0);
            }
            if(s.getCurrentSmoothedTickTime()>65){if(ticket!=null&&s.getTickCount()-checkTick>=180)release(level);return;}
            if(progress.status().equals("RETIRING")){
                if(progress.next()>=plan.retire().size()){
                    s.saveEverything(false,true,true);
                    progress=new Progress("COMPLETE",0,progress.matched(),progress.placed());
                    save(checkpoint,progress);publishFinishedOutline(data,plan,true);halted=true;
                    LogUtils.getLogger().info("GODONE_EXTERIOR_WALL_REGULARIZED modules={} placed={}",plan.batches().size(),progress.placed());
                    return;
                }
                var cleanup=plan.retire().get(progress.next());var cc=level.getChunkSource();
                var chunk=cc.getChunkNow(cleanup.chunk().x(),cleanup.chunk().z());
                if(chunk==null){request(s,level,cleanup.chunk());return;}
                for(var b:cleanup.pieces()){
                    var pos=new BlockPos(b.x(),b.y(),b.z());
                    if(chunk.getBlockState(pos).equals(oldMaterial(b.expected())))level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
                }
                progress=new Progress("RETIRING",progress.next()+1,progress.matched(),progress.placed());
                save(checkpoint,progress);release(level);return;
            }
            boolean checking=progress.status().equals("CHECKING");
            if(progress.next()>=plan.batches().size()){
                if(!checking&&revision){
                    progress=new Progress("RETIRING",0,progress.matched(),progress.placed());
                    save(checkpoint,progress);return;
                }
                if(!checking)s.saveEverything(false,true,true);
                progress=new Progress(checking?"BUILDING":"COMPLETE",0,progress.matched(),progress.placed());
                save(checkpoint,progress);
                if(!checking){
                    publishFinishedOutline(data,plan,revision);halted=true;
                    LogUtils.getLogger().info("GODONE_EXTERIOR_WALL_COMPLETE mechanical={} modules={} placed={}",mechanical,plan.batches().size(),progress.placed());
                }
                return;
            }
            var batch=plan.batches().get(progress.next());
            var cc=level.getChunkSource();
            var chunk=cc.getChunkNow(batch.chunk().x(),batch.chunk().z());
            if(chunk==null){request(s,level,batch.chunk());return;}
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
                    if(!canSwap(new BlockPos(p.x(),y,p.z()),state)||!state.getFluidState().isEmpty())throw new IllegalStateException("gateway clearance changed");
                }
                for(int y=bottom(w);y<=w.topY();y++){
                    var pos=new BlockPos(p.x(),y,p.z());
                    var live=chunk.getBlockState(pos);var target=targetState(w,y);
                    if(live.equals(target)){matched++;continue;}
                    if(!canSwap(pos,live)||!live.getFluidState().isEmpty()||chunk.getBlockEntity(pos)!=null)
                        throw new IllegalStateException("wall would touch a protected block in module "+progress.next());
                }
            }
            if(!checking)for(var w:batch.pieces()){
                var p=w.point();
                for(int y=bottom(w);y<=w.topY();y++){
                    var pos=new BlockPos(p.x(),y,p.z());var target=targetState(w,y);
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
    private void request(net.minecraft.server.MinecraftServer s,ServerLevel level,CityPlanner.Point key){
        if(ticket==null||s.getTickCount()-checkTick>=180){
            release(level);ticket=new ChunkPos(key.x(),key.z());checkTick=s.getTickCount();
            level.getChunkSource().addRegionTicket(ExteriorWallTerrain.SURVEY,ticket,0,ticket);
        }
    }
    private void publishFinishedOutline(Path dir,BuildPlan p,boolean revision)throws java.io.IOException {
        var index=new HashMap<CityPlanner.Point,ExteriorWallBuildPlan.Wall>();
        for(var m:p.batches())for(var w:m.pieces())index.put(w.point(),w);
        var ring=p.ring().stream().map(q->{var w=index.get(q);
            return Map.of("x",q.x(),"z",q.z(),"y",w.baseY()-1,"gate",w.gateway());}).toList();
        CityStartupAdapter.publish(dir.resolve(mechanical?"godone-mechanical-exterior-wall-v1.json":revision?"godone-villager-exterior-wall-regular-v1.json":"godone-villager-exterior-wall-v1.json"),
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
