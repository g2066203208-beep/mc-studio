package dev.realwalkers.city;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Authorized one-way construction in the canonical integrated world. A road never creates either city. */
final class IntercityRoadConstruction {
    record Node(int x,int z){}
    record Gate(Node point,int floor){}
    record Column(int x,int z,int floor,int distance){}
    record Batch(ChunkPos chunk,List<Column> columns){}
    record Work(List<Column> walkingLine,List<Batch> batches){}
    record Change(BlockPos at,BlockState target){}
    static final TicketType<ChunkPos> TICKET=TicketType.create("godone_intercity_road",Comparator.comparingLong(ChunkPos::toLong),300);
    private CompletableFuture<Work> job;
    private ExecutorService worker;
    private Work build;
    private boolean started,halt;
    private int batchIndex,ticketAt,placed,bridges,cuts,resumedAt;
    private ChunkPos ticket;
    private final boolean preview;
    private IntercityRoadConstruction(boolean preview){this.preview=preview;}
    static void register(boolean preview){
        var r=new IntercityRoadConstruction(preview);
        NeoForge.EVENT_BUS.addListener(r::tick);
        NeoForge.EVENT_BUS.addListener(r::stop);
    }
    private void tick(ServerTickEvent.Post e){
        var srv=e.getServer();
        if(halt||preview&&!CityStartupAdapter.isCanonicalWorld(srv)||srv.getPlayerCount()==0||srv.getTickCount()%4!=0)return;
        var dim=srv.overworld();
        try{
            var world=srv.getWorldPath(LevelResource.ROOT).resolve("data");
            boolean devRequest=preview&&!Boolean.getBoolean("godone.city.autoroad");
            Path dir;
            if(devRequest){
                var path=System.getProperty("godone.city.capture.dir","");
                if(!path.matches("/tmp/[A-Za-z0-9._-]+"))return;
                dir=Path.of(path);
            }else dir=world.resolve("godone-commercial-road");
            var output=dir.resolve("physical-road-complete.json");
            if(!started){
                var file=dir.resolve("commercial-corridor.json");
                var fixed=dir.resolve("commercial-fixed-alignment.json");
                if(Files.exists(output)||devRequest&&!Files.isRegularFile(dir.resolve("build-intercity-road.request")))return;
                Path firstWall=world.resolve("godone-villager-exterior-wall-regular-v1.json");
                if(!Files.isRegularFile(firstWall))firstWall=world.resolve("godone-villager-exterior-wall-v1.json");
                Path secondWall=world.resolve("godone-mechanical-exterior-wall-v1.json");
                if(!Files.isRegularFile(firstWall)||!Files.isRegularFile(secondWall))return;
                var first=gate(firstWall);var last=gate(secondWall);
                var control=new ArrayList<Node>();
                if(!devRequest){
                    var firstClaim=world.resolve("godone-villager-cohesive-territory-v3.json");
                    var lastClaim=world.resolve("godone-mechanical-cohesive-territory-v1.json");
                    if(!Files.isRegularFile(firstClaim)||!Files.isRegularFile(lastClaim))return;
                    var a=claim(firstClaim,dim.getSeed());var b=claim(lastClaim,dim.getSeed());
                    var used=new HashSet<CityPlanner.Point>();
                    for(var c:a.cells())used.add(c.point());
                    for(var c:b.cells())if(!used.add(c.point()))throw new IllegalArgumentException("overlapping road cities");
                    var src=port(first,a,used);var dst=port(last,b,used);
                    Files.createDirectories(dir);
                    worker=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"Godone automatic road planning");t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;});
                    started=true;
                    job=CompletableFuture.supplyAsync(()->{
                        var route=CommercialCorridor.scout(src,dst,520,24000,p->{
                            if(Thread.currentThread().isInterrupted())throw new CancellationException();
                            if(used.contains(p))return null;
                            var h=CityStartupAdapter.estimate(dim,p.x(),p.z());
                            return h==null?null:new CommercialCorridor.Sample(h.y(),h.water(),h.woods());
                        },true);
                        if(route.state()!=CommercialCorridor.State.FOUND)throw new IllegalStateException("no automatic safe corridor: "+route.state());
                        var points=new ArrayList<Node>();
                        for(var p:route.points())points.add(new Node(p.x()*16+8,p.z()*16+8));
                        return plan(dim,first,last,points);
                    },worker);
                    LogUtils.getLogger().info("GODONE_ROAD_AUTO_START no_debug_request=true");
                    return;
                }
                if(Files.isRegularFile(fixed)){
                    var profile=JsonParser.parseString(Files.readString(fixed)).getAsJsonObject();
                    if(!"AUTHORIZED_FIXED_DRAFT".equals(profile.get("phase").getAsString())||
                        profile.get("seed").getAsLong()!=dim.getSeed())throw new IllegalArgumentException("invalid fixed line manifest");
                    var points=profile.getAsJsonArray("points");
                    if(points.size()<2||points.size()>2400)throw new IllegalArgumentException("fixed line point count");
                    for(var entry:points){
                        var p=entry.getAsJsonObject();var n=new Node(p.get("x").getAsInt(),p.get("z").getAsInt());
                        if(!control.isEmpty()){
                            var a=control.getLast();
                            if(Math.abs((long)n.x()-a.x())+Math.abs((long)n.z()-a.z())>64)
                                throw new IllegalArgumentException("fixed line has a jump");
                        }
                        control.add(n);
                    }
                    if(!control.getFirst().equals(first.point())||!control.getLast().equals(last.point()))
                        throw new IllegalArgumentException("fixed line must terminate at the real completed gates");
                } else {
                    if(!Files.isRegularFile(file))return;
                    var doc=JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                    var links=new Gson().fromJson(doc.get("route"),CommercialCorridor.Result.class);
                    if(links.state()!=CommercialCorridor.State.FOUND){halt=true;LogUtils.getLogger().warn("GODONE_ROAD_NO_CORRIDOR state={}",links.state());return;}
                    for(var p:links.points())control.add(new Node(p.x()*16+8,p.z()*16+8));
                }
                worker=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"Godone route grading");t.setDaemon(true);return t;});
                started=true;job=CompletableFuture.supplyAsync(()->plan(dim,first,last,control),worker);
                LogUtils.getLogger().info("GODONE_ROAD_PHYSICAL_PLAN_START waypoints={} fixed={}",control.size(),Files.isRegularFile(fixed));
                return;
            }
            if(build==null){
                if(job==null||!job.isDone())return;
                build=job.join();job=null;worker.shutdown();worker=null;
                if(devRequest)resumedAt=batchIndex=verifiedPreviewPrefix(dir,build.batches().size());
                LogUtils.getLogger().info("GODONE_ROAD_PHYSICAL_START length={} modules={}",build.walkingLine().size(),build.batches().size());
            }
            if(srv.getCurrentSmoothedTickTime()>62)return;
            if(batchIndex==build.batches().size()){
                srv.saveEverything(false,true,true);
                CityStartupAdapter.publish(output,new Gson().toJson(Map.of("status","COMPLETE","resumedAtModule",resumedAt,"metricScope",resumedAt==0?"THIS_FULL_RUN":"AFTER_VERIFIED_PREFIX","placed",placed,"bridgeColumns",bridges,"cutColumns",cuts,"route",build.walkingLine())));
                halt=true;LogUtils.getLogger().info("GODONE_ROAD_PHYSICAL_COMPLETE length={} placed={} bridges={} cuts={}",build.walkingLine().size(),placed,bridges,cuts);return;
            }
            var batch=build.batches().get(batchIndex);
            var now=dim.getChunkSource().getChunkNow(batch.chunk().x,batch.chunk().z);
            if(now==null){
                if(ticket==null||srv.getTickCount()-ticketAt>240){
                    release(dim);ticket=batch.chunk();ticketAt=srv.getTickCount();
                    dim.getChunkSource().addRegionTicket(TICKET,ticket,0,ticket);
                }
                return;
            }
            var changes=new LinkedHashMap<BlockPos,BlockState>();
            int deck=0,tunnel=0;
            for(var c:batch.columns()){
                var base=new BlockPos(c.x(),c.floor(),c.z());
                if(now.getAllStarts().values().stream().anyMatch(s->s.isValid()&&s.getBoundingBox().isInside(base)))
                    throw new IllegalStateException("existing structure on engineering corridor");
                var pavement=now.getBlockState(base);
                if(now.getBlockEntity(base)!=null||!(allowedFloor(pavement)||naturalSpecific(dim,base,pavement)))throw new IllegalStateException("protected road surface at "+base+": "+pavement);
                boolean lifted=now.getBlockState(base.below()).isAir()||!now.getFluidState(base.below()).isEmpty();
                if(lifted)deck++;
                var filler=lifted?Blocks.STONE_BRICKS.defaultBlockState():Blocks.COARSE_DIRT.defaultBlockState();
                changes.put(base,filler);
                var center=build.walkingLine().get(c.distance());
                if(lifted&&c.distance()%16==0&&center.x()==c.x()&&center.z()==c.z()){
                    var pile=new ArrayList<Change>();boolean rooted=false;
                    for(int drop=1;drop<=56&&base.getY()-drop>dim.getMinBuildHeight();drop++){
                        var at=base.below(drop);var b=now.getBlockState(at);var fluid=b.getFluidState();
                        if(now.getBlockEntity(at)!=null)break;
                        if(!b.isAir()&&fluid.isEmpty()){rooted=b.isSolidRender(now,at);break;}
                        if(!fluid.isEmpty()&&!fluid.is(net.minecraft.tags.FluidTags.WATER))break;
                        if(!b.isAir()&&!b.is(Blocks.WATER))break; // water plants and structures stay in place
                        var pillar=Blocks.COBBLESTONE_WALL.defaultBlockState().setValue(
                            net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED,!fluid.isEmpty());
                        pile.add(new Change(at,pillar));
                    }
                    if(rooted)for(var at:pile)changes.put(at.at(),at.target());
                }
                for(int k=1;k<=4;k++){
                    var at=base.above(k);var old=now.getBlockState(at);
                    if(old.isAir())continue;
                    if(now.getBlockEntity(at)!=null||!old.getFluidState().isEmpty()||!(natural(old)||naturalSpecific(dim,at,old)))
                        throw new IllegalStateException("protected road clearance at "+at+": "+old);
                    changes.put(at,Blocks.AIR.defaultBlockState());if(k==4)tunnel++;
                }
            }
            for(var q:changes.entrySet())if(dim.setBlock(q.getKey(),q.getValue(),3))placed++;
            bridgeCheckpoint(dir,++batchIndex,build.batches().size(),placed);
            bridges+=deck;cuts+=tunnel;release(dim);
            if(batchIndex%80==0){
                srv.saveEverything(false,true,true);
                LogUtils.getLogger().info("GODONE_ROAD_PHYSICAL_SAVED completed_modules={}",batchIndex);
            }
            if(batchIndex%40==0)LogUtils.getLogger().info("GODONE_ROAD_PHYSICAL_PROGRESS {}/{} placed={}",batchIndex,build.batches().size(),placed);
        }catch(Exception ex){
            release(dim);halt=true;
            LogUtils.getLogger().warn("GODONE_ROAD_PHYSICAL_STOP module="+batchIndex,ex);
        }
    }
    private static boolean naturalSpecific(ServerLevel dim,BlockPos at,BlockState state){
        var stateId=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
        boolean clay=stateId.getNamespace().equals("minecraft")
            &&Set.of("terracotta","orange_terracotta","yellow_terracotta","red_terracotta",
                "white_terracotta","light_gray_terracotta","brown_terracotta").contains(stateId.getPath());
        if(!clay&&!state.is(Blocks.BLUE_ICE))return false;
        var biome=dim.getBiome(at);
        var biomes=net.minecraft.world.level.biome.Biomes.BADLANDS;
        boolean coreBadlands=biome.is(biomes)||biome.is(net.minecraft.world.level.biome.Biomes.ERODED_BADLANDS)
            ||biome.is(net.minecraft.world.level.biome.Biomes.WOODED_BADLANDS);
        if(clay){
            if(!coreBadlands&&!biome.is(net.minecraft.world.level.biome.Biomes.DESERT))return false;
        }else if(!biome.is(net.minecraft.world.level.biome.Biomes.FROZEN_OCEAN)
            &&!biome.is(net.minecraft.world.level.biome.Biomes.DEEP_FROZEN_OCEAN))return false;
        int contiguous=0, horizontalSame=0;
        boolean layerBelow=false;
        for(var face:net.minecraft.core.Direction.values()){
            var p=at.relative(face);
            var chunk=dim.getChunkSource().getChunkNow(p.getX()>>4,p.getZ()>>4);
            if(chunk==null)continue;
            var q=chunk.getBlockState(p);
            if(clay){
                var neighbor=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(q.getBlock());
                if(q.is(state.getBlock())&&face.getAxis().isHorizontal())horizontalSame++;
                if(face==net.minecraft.core.Direction.DOWN&&neighbor.getNamespace().equals("minecraft")
                    &&neighbor.getPath().endsWith("terracotta"))layerBelow=true;
            }else if(q.is(Blocks.PACKED_ICE)||q.is(Blocks.BLUE_ICE)||q.is(Blocks.WATER))contiguous++;
        }
        if(!clay)return contiguous>=2;
        if(layerBelow&&horizontalSame>=2)return true;
        var home=dim.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4);
        if(home==null)return false;
        int clayCount=0, mixedSediment=0, verticalLevels=0,samples=0;
        var strata=new HashSet<String>();
        for(int y=-4;y<=2;y++){
            boolean foundClay=false;
            for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++){
                var p=at.offset(x,y,z);
                if((p.getX()>>4)!=(at.getX()>>4)||(p.getZ()>>4)!=(at.getZ()>>4))continue;
                samples++;
                var q=home.getBlockState(p);
                var key=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(q.getBlock());
                if(key.getNamespace().equals("minecraft")&&key.getPath().endsWith("terracotta")
                    &&!key.getPath().contains("glazed")){foundClay=true;clayCount++;strata.add(key.getPath());}
                else if(q.is(BlockTags.SAND)||q.is(Blocks.SANDSTONE)||q.is(Blocks.RED_SANDSTONE))mixedSediment++;
            }
            if(foundClay)verticalLevels++;
        }
        // A natural cliff at a chunk boundary may have no same-color horizontal neighbors in the loaded cell.
        return clayCount>=8 && verticalLevels>=3 && (layerBelow || (strata.size()>=2 &&
            (coreBadlands&&clayCount>=40&&2*(clayCount+mixedSediment)>=samples
                ||mixedSediment>=6&&4*(clayCount+mixedSediment)>=3*samples)));
    }
    private static boolean allowedFloor(BlockState q){
        return q.isAir()||q.is(Blocks.WATER)||q.is(Blocks.COARSE_DIRT)||q.is(Blocks.STONE_BRICKS)||natural(q);
    }
    private static boolean natural(BlockState t){
        var id=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(t.getBlock());
        if(t.canBeReplaced()&&t.getFluidState().isEmpty())return true;
        if(id.getNamespace().equals("minecraft")&&(t.is(BlockTags.TALL_FLOWERS)||id.getPath().endsWith("_ore")||
            Set.of("glow_lichen","dripstone_block","pointed_dripstone","moss_block","moss_carpet","ice","packed_ice").contains(id.getPath())))return true;
        if(id.getNamespace().equals("create")&&id.getPath().equals("zinc_ore"))return true;
        return t.is(BlockTags.DIRT)||t.is(BlockTags.SAND)||t.is(BlockTags.BASE_STONE_OVERWORLD)||t.is(BlockTags.LOGS)||
               t.is(BlockTags.LEAVES)||t.is(BlockTags.SMALL_FLOWERS)||t.is(Blocks.GRAVEL)||t.is(Blocks.SNOW)||
               t.is(Blocks.SNOW_BLOCK)||t.is(Blocks.SHORT_GRASS)||t.is(Blocks.TALL_GRASS)||t.is(Blocks.FERN)||
               t.is(Blocks.DEAD_BUSH)||t.is(Blocks.CACTUS)||t.is(Blocks.RED_SANDSTONE)||t.is(Blocks.SANDSTONE)||
               t.is(Blocks.COAL_ORE)||t.is(Blocks.IRON_ORE)||t.is(Blocks.COPPER_ORE)||t.is(Blocks.CALCITE);
    }
    private static CityPlanner.City claim(Path path,long seed)throws java.io.IOException {
        var root=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        var plan=new Gson().fromJson(root.get("plan"),CityPlanner.Plan.class);
        if(plan.seed()!=seed||plan.cities().size()!=1)throw new IllegalArgumentException("wrong road territory");
        return plan.cities().getFirst();
    }
    private static CityPlanner.Point port(Gate gate,CityPlanner.City city,Set<CityPlanner.Point> owned){
        var p=new CityPlanner.Point(gate.point().x()>>4,gate.point().z()>>4);
        var edge=city.enclosure().stream().filter(e->e.point().equals(p)&&e.side().equals(city.gate().side())).findFirst()
            .orElseThrow(()->new IllegalArgumentException("finished gate does not meet the territory edge"));
        var outside=edge.side().from(p);
        if(owned.contains(outside))throw new IllegalArgumentException("gate exits into another territory");
        return outside;
    }
    private static Gate gate(Path path)throws java.io.IOException {
        var file=JsonParser.parseString(Files.readString(path)).getAsJsonObject();
        if(!"COMPLETE".equals(file.get("status").getAsString()))throw new IllegalArgumentException("wall is not finalized");
        var part=file.getAsJsonObject("plan").getAsJsonArray("rim");
        int x=0,y=0,z=0,n=0;
        for(var entry:part){var p=entry.getAsJsonObject();if(p.get("gate").getAsBoolean()){
            x+=p.get("x").getAsInt();y+=p.get("y").getAsInt();z+=p.get("z").getAsInt();n++;
        }}
        if(n!=5)throw new IllegalStateException("actual five-block city gate not found");
        return new Gate(new Node(x/n,z/n),Math.round((float)y/n));
    }
    private static Work plan(ServerLevel dim,Gate start,Gate finish,List<Node> route){
        var from=start.point();var to=finish.point();
        if(!(dim.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator gen))throw new IllegalArgumentException("unknown generator");
        var points=new ArrayList<Node>();
        points.add(from);points.addAll(route);points.add(to);
        var line=new ArrayList<Node>();var visited=new HashSet<Node>();
        line.add(from);visited.add(from);
        for(int i=1;i<points.size();i++){
            var a=line.getLast();var b=points.get(i);
            int x=a.x,z=a.z,nx=Math.abs(b.x-x),nz=Math.abs(b.z-z),ix=0,iz=0;
            int dx=Integer.compare(b.x,x),dz=Integer.compare(b.z,z);
            while(ix<nx||iz<nz){
                if(iz==nz||ix<nx&&(1L+2*ix)*nz<(1L+2*iz)*nx){x+=dx;ix++;}else{z+=dz;iz++;}
                var p=new Node(x,z);
                if(!visited.add(p)){
                    while(!line.getLast().equals(p))visited.remove(line.removeLast());
                }else line.add(p);
            }
        }
        if(line.size()<1500||line.size()>18000)throw new IllegalStateException("road outside project length bounds");
        var random=dim.getChunkSource().randomState();
        var survey=new TreeMap<Integer,Integer>();
        for(int i=0;i<line.size();i+=7)survey.put(i,height(dim,gen,random,line.get(i)));
        survey.put(line.size()-1,height(dim,gen,random,to));
        survey.put(0,start.floor());survey.put(line.size()-1,finish.floor());
        var firstFloor=start.floor();var lastFloor=finish.floor();
        var smooth=new int[line.size()];
        for(int i=0;i<line.size();i++){
            var a=survey.floorEntry(i);var b=survey.ceilingEntry(i);
            int y=(a.getValue()+b.getValue())/2;
            int d=Math.min(i,line.size()-1-i);
            if(d>24){
                var span=survey.subMap(Math.max(0,i-71),true,Math.min(line.size()-1,i+71),true).values().stream().sorted().toList();
                y=span.get(span.size()/2);
            }
            smooth[i]=y;
        }
        smooth[0]=firstFloor;smooth[smooth.length-1]=lastFloor;
        for(int i=1;i<smooth.length;i++)smooth[i]=Math.max(smooth[i-1]-1,Math.min(smooth[i-1]+1,smooth[i]));
        for(int i=smooth.length-2;i>=0;i--)smooth[i]=Math.max(smooth[i+1]-1,Math.min(smooth[i+1]+1,smooth[i]));
        var area=new LinkedHashMap<Node,Column>();var walking=new ArrayList<Column>();
        for(int i=0;i<line.size();i++){
            var q=line.get(i);int y=smooth[i];
            walking.add(new Column(q.x,q.z,y,i));
            // Narrow approaches stay within the existing five-block gateway.
            int radius=i<8||i>=line.size()-8?1:2;
            if(i<5||i>=line.size()-4)continue;
            for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++){
                var k=new Node(q.x+dx,q.z+dz);
                var v=new Column(k.x,k.z,y,i);
                var old=area.get(k);
                if(old==null||dx==0&&dz==0)area.put(k,v);
            }
        }
        var chunks=new LinkedHashMap<ChunkPos,List<Column>>();
        for(var q:area.values())chunks.computeIfAbsent(new ChunkPos(q.x>>4,q.z>>4),k->new ArrayList<>()).add(q);
        return new Work(List.copyOf(walking),chunks.entrySet().stream().map(e->new Batch(e.getKey(),List.copyOf(e.getValue()))).toList());
    }
    private static int height(ServerLevel dim,NoiseBasedChunkGenerator gen,net.minecraft.world.level.levelgen.RandomState random,Node q){
        if(Thread.currentThread().isInterrupted())throw new CancellationException();
        int y=gen.getBaseHeight(q.x,q.z,net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,dim,random)-1;
        var column=gen.getBaseColumn(q.x,q.z,dim,random);
        if(!column.getBlock(y).getFluidState().isEmpty())return y+2;
        return y;
    }
    // Debug-only explicitly certified prefix after native save ACK; never used by automatic worlds.
    private static int verifiedPreviewPrefix(Path dir,int total)throws Exception{
        Path resume=dir.resolve("physical-road-resume.json");
        if(!Files.isRegularFile(resume,LinkOption.NOFOLLOW_LINKS))return 0;
        if(Files.size(resume)>1024)throw new IllegalArgumentException("invalid resume manifest length");
        var token=JsonParser.parseString(Files.readString(resume)).getAsJsonObject();
        var fixed=dir.resolve("commercial-fixed-alignment.json");
        var digest=java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
            .digest(Files.readAllBytes(fixed)));
        int next=token.get("next").getAsInt();
        if(!"NATIVE_SAVE_ACKNOWLEDGED".equals(token.get("phase").getAsString())
            ||!digest.equals(token.get("alignmentSha256").getAsString())
            ||total!=token.get("total").getAsInt()||next<1||next>=total)
            throw new IllegalArgumentException("saved prefix does not match this construction plan");
        LogUtils.getLogger().info("GODONE_ROAD_PHYSICAL_RESUME confirmed_saved_prefix={}/{}",next,total);
        return next;
    }
    private static void bridgeCheckpoint(Path dir,int next,int total,int count)throws java.io.IOException{
        var dst=dir.resolve("physical-road-progress.json");
        var temp=Files.createTempFile(dir,"road-checkpoint-",".tmp");
        try{
            Files.writeString(temp,new Gson().toJson(Map.of("next",next,"total",total,"placed",count)));
            Files.move(temp,dst,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(temp);}
    }
    private void release(ServerLevel l){if(ticket!=null){l.getChunkSource().removeRegionTicket(TICKET,ticket,0,ticket);ticket=null;}}
    private void stop(ServerStoppingEvent e){release(e.getServer().overworld());if(job!=null)job.cancel(true);if(worker!=null)worker.shutdownNow();}
}
